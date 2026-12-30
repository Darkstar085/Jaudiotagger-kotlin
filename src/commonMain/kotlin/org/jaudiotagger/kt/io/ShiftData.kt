package org.jaudiotagger.kt.io

/**
 * Shifts file content to grow or shrink the metadata area without loading
 * the whole file into memory. Ported from `org.jaudiotagger.utils.ShiftData`.
 */
internal object ShiftData {

    /** Chunk size for copy operations; kept moderate for low-memory devices. */
    private const val CHUNK_SIZE = 1024 * 1024

    private fun readExact(io: FileIo, dest: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val n = io.read(dest, total, length - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    /**
     * Shifts everything from the current [FileIo.position] to end of file forward by
     * [offset] bytes (backward when negative, truncating the file).
     * Copies chunks starting from the end of the file so regions may overlap safely.
     */
    fun shiftDataByOffsetToMakeSpace(io: FileIo, offset: Int) {
        if (offset == 0) return
        if (offset < 0) {
            shiftDataByOffsetToShrinkSpace(io, -offset)
            return
        }
        val startPos = io.position
        val amountToBeWritten = io.size - startPos
        val count = amountToBeWritten / CHUNK_SIZE
        val mod = amountToBeWritten % CHUNK_SIZE

        val chunk = ByteArray(CHUNK_SIZE)
        var readPos = io.size - CHUNK_SIZE
        var writePos = io.size - CHUNK_SIZE + offset

        for (i in 0 until count) {
            io.position = readPos
            val read = readExact(io, chunk, CHUNK_SIZE)
            io.position = writePos
            io.write(chunk, 0, read)
            readPos -= CHUNK_SIZE
            writePos -= CHUNK_SIZE
        }

        if (mod > 0) {
            val rest = ByteArray(mod.toInt())
            io.position = startPos
            val read = readExact(io, rest, rest.size)
            io.position = startPos + offset
            io.write(rest, 0, read)
        }
    }

    /**
     * Shifts everything from the current [FileIo.position] to end of file backward by
     * [shrinkBy] bytes and truncates the file. Copies front-to-back, which is safe
     * because destination is always before source.
     */
    fun shiftDataByOffsetToShrinkSpace(io: FileIo, shrinkBy: Int) {
        if (shrinkBy == 0) return
        val startPos = io.position
        val amountToBeWritten = io.size - startPos
        val count = amountToBeWritten / CHUNK_SIZE
        val mod = amountToBeWritten % CHUNK_SIZE

        val chunk = ByteArray(CHUNK_SIZE)
        var readPos = startPos
        var writePos = startPos - shrinkBy

        for (i in 0 until count) {
            io.position = readPos
            val read = readExact(io, chunk, CHUNK_SIZE)
            io.position = writePos
            io.write(chunk, 0, read)
            readPos += CHUNK_SIZE
            writePos += CHUNK_SIZE
        }

        if (mod > 0) {
            val rest = ByteArray(mod.toInt())
            io.position = readPos
            val read = readExact(io, rest, rest.size)
            io.position = writePos
            io.write(rest, 0, read)
        }

        io.truncate(startPos - shrinkBy + amountToBeWritten)
    }
}
