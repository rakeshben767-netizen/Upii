package com.example.domain

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code Generator (Byte mode, ECC Level M, Versions 1..10).
 * Works 100% offline with zero external library dependencies.
 */
object QrCodeGenerator {

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11d
        }
        for (i in 255 until 512) EXP[i] = EXP[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var result = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(result.size + 1)
            val root = EXP[i]
            for (j in result.indices) {
                next[j] = next[j] xor result[j]
                next[j + 1] = next[j + 1] xor gfMul(result[j], root)
            }
            result = next
        }
        return result
    }

    private fun rsRemainder(data: ByteArray, ecCount: Int): ByteArray {
        val gen = rsGeneratorPoly(ecCount)
        val result = IntArray(ecCount)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor result[0]
            System.arraycopy(result, 1, result, 0, ecCount - 1)
            result[ecCount - 1] = 0
            for (j in 0 until ecCount) {
                result[j] = result[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return ByteArray(ecCount) { result[it].toByte() }
    }

    // Version specs for ECC Level M: (version, dataCodewords, ecPerBlock, g1Blocks, g1Data, g2Blocks, g2Data, alignCenters)
    private data class VersionSpec(
        val version: Int,
        val totalData: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int,
        val g2Data: Int,
        val align: IntArray,
    )

    private val SPECS = listOf(
        VersionSpec(1, 16, 10, 1, 16, 0, 0, intArrayOf()),
        VersionSpec(2, 28, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 44, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 64, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 86, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 108, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 124, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 154, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42)),
        VersionSpec(9, 182, 22, 3, 36, 2, 37, intArrayOf(6, 26, 46)),
        VersionSpec(10, 216, 26, 4, 43, 1, 44, intArrayOf(6, 28, 50)),
    )

    fun encodeToMatrix(content: String): Array<BooleanArray> {
        val raw = content.toByteArray(Charsets.UTF_8)
        val spec = SPECS.firstOrNull {
            val countBits = if (it.version <= 9) 8 else 16
            val neededBits = 4 + countBits + raw.size * 8
            (neededBits + 7) / 8 <= it.totalData
        } ?: SPECS.last()

        val truncated = if (raw.size > spec.totalData - 3) raw.copyOf(spec.totalData - 3) else raw
        val bits = StringBuilder()
        bits.append("0100") // Byte mode indicator
        val countLen = if (spec.version <= 9) 8 else 16
        bits.append(truncated.size.toString(2).padStart(countLen, '0'))
        for (b in truncated) bits.append((b.toInt() and 0xFF).toString(2).padStart(8, '0'))

        val maxBits = spec.totalData * 8
        val term = minOf(4, maxBits - bits.length)
        repeat(term) { bits.append('0') }
        while (bits.length % 8 != 0) bits.append('0')

        val dataBytes = mutableListOf<Byte>()
        for (i in bits.indices step 8) {
            dataBytes.add(bits.substring(i, i + 8).toInt(2).toByte())
        }
        val pad = byteArrayOf(0xEC.toByte(), 0x11.toByte())
        var pIdx = 0
        while (dataBytes.size < spec.totalData) {
            dataBytes.add(pad[pIdx % 2])
            pIdx++
        }

        // Split into RS blocks
        val dataBlocks = mutableListOf<ByteArray>()
        val ecBlocks = mutableListOf<ByteArray>()
        var offset = 0
        repeat(spec.g1Blocks) {
            val block = dataBytes.subList(offset, offset + spec.g1Data).toByteArray()
            offset += spec.g1Data
            dataBlocks.add(block)
            ecBlocks.add(rsRemainder(block, spec.ecPerBlock))
        }
        repeat(spec.g2Blocks) {
            val block = dataBytes.subList(offset, offset + spec.g2Data).toByteArray()
            offset += spec.g2Data
            dataBlocks.add(block)
            ecBlocks.add(rsRemainder(block, spec.ecPerBlock))
        }

        // Interleave data then ECC codewords
        val stream = mutableListOf<Byte>()
        val maxDataLen = dataBlocks.maxOf { it.size }
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) if (i < blk.size) stream.add(blk[i])
        }
        for (i in 0 until spec.ecPerBlock) {
            for (blk in ecBlocks) stream.add(blk[i])
        }

        val size = spec.version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            modules[y][x] = dark
            isFunc[y][x] = true
        }

        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunc(x, y, dist != 2 && dist != 4)
                }
            }
        }

        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Timing patterns
        for (i in 0 until size) {
            if (!isFunc[6][i]) setFunc(i, 6, i % 2 == 0)
            if (!isFunc[i][6]) setFunc(6, i, i % 2 == 0)
        }

        // Alignment patterns
        val align = spec.align
        for (i in align.indices) {
            for (j in align.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == align.lastIndex) || (i == align.lastIndex && j == 0)) continue
                val cx = align[i]
                val cy = align[j]
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info strips + dark module
        for (i in 0..8) {
            if (i != 6) {
                isFunc[8][i] = true
                isFunc[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunc[8][size - 1 - i] = true
            isFunc[size - 1 - i][8] = true
        }
        setFunc(8, size - 8, true)

        // Version info (v >= 7)
        if (spec.version >= 7) {
            val rem = bchRemainder(spec.version shl 12, 0x1F25, 12)
            val vBits = (spec.version shl 12) or rem
            for (i in 0 until 18) {
                val bit = ((vBits ushr i) and 1) == 1
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunc(a, b, bit)
                setFunc(b, a, bit)
            }
        }

        // Place codeword bits in zigzag columns
        var bitIdx = 0
        var upward = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (step in 0 until size) {
                val y = if (upward) size - 1 - step else step
                for (colOff in 0..1) {
                    val x = right - colOff
                    if (!isFunc[y][x]) {
                        val dark = if (bitIdx < stream.size * 8) {
                            val b = stream[bitIdx / 8].toInt() and 0xFF
                            ((b ushr (7 - (bitIdx % 8))) and 1) == 1
                        } else {
                            false
                        }
                        modules[y][x] = dark
                        bitIdx++
                    }
                }
            }
            upward = !upward
            right -= 2
        }

        // Select best mask (0..7) by penalty score
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            val trial = Array(size) { y -> modules[y].clone() }
            applyMask(trial, isFunc, mask)
            drawFormatInfo(trial, mask)
            val penalty = computePenalty(trial)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
            }
        }

        applyMask(modules, isFunc, bestMask)
        drawFormatInfo(modules, bestMask)
        return modules
    }

    private fun bchRemainder(value: Int, generator: Int, bits: Int): Int {
        var v = value
        val msb = 31 - Integer.numberOfLeadingZeros(generator)
        while (31 - Integer.numberOfLeadingZeros(v) >= msb) {
            val shift = (31 - Integer.numberOfLeadingZeros(v)) - msb
            v = v xor (generator shl shift)
        }
        return v and ((1 shl bits) - 1)
    }

    private fun drawFormatInfo(m: Array<BooleanArray>, mask: Int) {
        val size = m.size
        // ECC Level M = 00
        val data = mask and 0x7
        val fmt = ((data shl 10) or bchRemainder(data shl 10, 0x537, 10)) xor 0x5412

        fun bit(i: Int): Boolean = ((fmt ushr i) and 1) == 1
        for (i in 0..5) m[i][8] = bit(i)
        m[7][8] = bit(6)
        m[8][8] = bit(7)
        m[8][7] = bit(8)
        for (i in 9..14) m[8][14 - i] = bit(i)

        for (i in 0..7) m[8][size - 1 - i] = bit(i)
        for (i in 8..14) m[size - 15 + i][8] = bit(i)
        m[size - 8][8] = true
    }

    private fun applyMask(m: Array<BooleanArray>, isFunc: Array<BooleanArray>, mask: Int) {
        val size = m.size
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (isFunc[y][x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((x / 3) + (y / 2)) % 2 == 0
                    5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                    6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                    else -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
                }
                if (invert) m[y][x] = !m[y][x]
            }
        }
    }

    private fun computePenalty(m: Array<BooleanArray>): Int {
        val size = m.size
        var penalty = 0
        // Rule 1: horizontal/vertical runs
        for (y in 0 until size) {
            var run = 1
            for (x in 1 until size) {
                if (m[y][x] == m[y][x - 1]) run++ else {
                    if (run >= 5) penalty += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) penalty += 3 + (run - 5)
        }
        for (x in 0 until size) {
            var run = 1
            for (y in 1 until size) {
                if (m[y][x] == m[y - 1][x]) run++ else {
                    if (run >= 5) penalty += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) penalty += 3 + (run - 5)
        }
        // Rule 2: 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y][x]
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) penalty += 3
            }
        }
        return penalty
    }

    fun renderBitmap(
        content: String,
        targetSizePx: Int = 640,
        quietZoneModules: Int = 4,
        foregroundColor: Int = Color.parseColor("#0B3B2E"),
        backgroundColor: Int = Color.WHITE,
    ): Bitmap {
        val matrix = encodeToMatrix(content)
        val totalModules = matrix.size + quietZoneModules * 2
        val scale = maxOf(2, targetSizePx / totalModules)
        val dim = totalModules * scale
        val pixels = IntArray(dim * dim) { backgroundColor }
        for (y in matrix.indices) {
            for (x in matrix.indices) {
                if (matrix[y][x]) {
                    val startX = (x + quietZoneModules) * scale
                    val startY = (y + quietZoneModules) * scale
                    for (py in startY until startY + scale) {
                        val row = py * dim
                        for (px in startX until startX + scale) {
                            pixels[row + px] = foregroundColor
                        }
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, dim, dim, Bitmap.Config.ARGB_8888)
    }
}
