package com.orora.player

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile

/** Round-3 issue 4: minimal ID3v2 tag reader (NO new dependencies — pure
 *  java.io). Parses the tag header + text frames TIT2/TT2 (title),
 *  TPE1/TP1 (artist) and TALB/TAL (album) across ID3v2.2 (3-byte IDs,
 *  3-byte regular sizes), v2.3 (4-byte IDs, 4-byte regular sizes) and v2.4
 *  (4-byte synchsafe sizes). Handles the unsynchronisation flag (0xFF 0x00
 *  → 0xFF), extended headers and footers, and the four text encodings
 *  (ISO-8859-1 / UTF-16-with-BOM / UTF-16BE / UTF-8).
 *
 *  Returns null when the file has no readable ID3v2 tag — callers then fall
 *  back to the filename heuristic in PlaybackService.splitTitle. */
data class Id3Tags(val title: String?, val artist: String?, val album: String?) {

    companion object {
        fun parse(file: File): Id3Tags? = try {
            RandomAccessFile(file, "r").use { raf ->
                // Round-9: only the head matters — ID3v2 lives at the front of
                // the file; reading 1 MB keeps big files cheap.
                val n = minOf(raf.length(), 1L shl 20).toInt()
                val head = ByteArray(n)
                raf.seek(0)
                raf.readFully(head)
                parseBytes(head)
            }
        } catch (_: Exception) {
            null
        }

        /** Round-9 issue 2: parse tags straight from a content/file Uri — the
         *  streaming engine never writes a temp file, so the load path reads
         *  the head (1 MB) through the ContentResolver instead. */
        fun parse(context: Context, uri: Uri): Id3Tags? = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val head = ByteArray(1 shl 20)
                var total = 0
                while (total < head.size) {
                    val r = input.read(head, total, head.size - total)
                    if (r <= 0) break
                    total += r
                }
                parseBytes(if (total == head.size) head else head.copyOf(total))
            }
        } catch (_: Exception) {
            null
        }

        private fun parseBytes(header: ByteArray): Id3Tags? {
                if (header.size < 10) return null
                if (header[0].toInt() != 0x49 || header[1].toInt() != 0x44 || header[2].toInt() != 0x33) return null // "ID3"
                val major = header[3].toInt() and 0xFF
                if (major !in 2..4) return null
                val flags = header[5].toInt() and 0xFF
                val unsynchronisation = (flags and 0x80) != 0
                val extendedHeader = (flags and 0x40) != 0 && major >= 3
                val footerPresent = (flags and 0x10) != 0 && major >= 4

                // Tag size: synchsafe 4x7-bit for v2.3/v2.4, plain 3x8-bit for v2.2.
                val tagSize: Int = if (major == 2) {
                    ((header[6].toInt() and 0xFF) shl 16) or
                        ((header[7].toInt() and 0xFF) shl 8) or
                        (header[8].toInt() and 0xFF)
                } else {
                    synchsafe(header, 6)
                }
                if (tagSize <= 0) return null
                val bodyLen = minOf(tagSize, header.size - 10)
                if (bodyLen <= 0) return null
                var body = header.copyOfRange(10, 10 + bodyLen)

                // Unsynchronisation: strip stuffed 0x00 after 0xFF (whole-tag in
                // v2.3; v2.4 is per-frame but a global pass is the common
                // approximation and safe for text frames).
                if (unsynchronisation) body = deunsynchronise(body)

                var pos = 0
                var title: String? = null
                var artist: String? = null
                var album: String? = null

                // Extended header: size field excludes itself; skip past it.
                if (extendedHeader) {
                    val extSize = if (major == 4) synchsafe(body, pos) else beInt(body, pos)
                    if (extSize + 4 > bodyLen) return null
                    pos += extSize + 4
                }

                val idLen = if (major == 2) 3 else 4
                val headerLen = if (major == 2) 6 else 10
                while (pos + headerLen <= bodyLen) {
                    val id = String(body, pos, idLen, Charsets.ISO_8859_1)
                    // Padding / garbage frame → stop.
                    if (id[0].code == 0) break
                    val size: Int = if (major == 2) {
                        beInt24(body, pos + idLen)
                    } else if (major == 4) {
                        synchsafe(body, pos + idLen)
                    } else {
                        beInt(body, pos + idLen)
                    }
                    if (size <= 0 || pos + headerLen + size > bodyLen) break
                    val frameFlags = if (major >= 3) ((body[pos + idLen + 4].toInt() and 0xFF) shl 8) or (body[pos + idLen + 5].toInt() and 0xFF) else 0
                    val compressed = (frameFlags and 0x0080) != 0
                    val encrypted = (frameFlags and 0x0040) != 0
                    val grouped = (frameFlags and 0x0020) != 0
                    if (!compressed && !encrypted) {
                        var dataStart = pos + headerLen
                        var dataLen = size
                        // v2.4 data-length indicator (flag bit 1): first 4 bytes
                        // of the payload hold the real length — skip the field.
                        if (major == 4 && (frameFlags and 0x0002) != 0 && dataLen >= 5) {
                            dataStart += 4
                            dataLen -= 4
                        }
                        if (grouped) { /* block frames carry no inline text — skip */ }
                        else if (id == "TIT2" || id == "TT2") {
                            title = decodeText(body, dataStart, dataLen) ?: title
                        } else if (id == "TPE1" || id == "TP1") {
                            artist = decodeText(body, dataStart, dataLen) ?: artist
                        } else if (id == "TALB" || id == "TAL") {
                            album = decodeText(body, dataStart, dataLen) ?: album
                        }
                    }
                    pos += headerLen + size
                    if (title != null && artist != null && album != null) break
                }
                if (footerPresent) { /* 10-byte footer after the body — already excluded */ }
                if (title == null && artist == null && album == null) return null
                return Id3Tags(title, artist, album)
        }

        private fun synchsafe(b: ByteArray, o: Int): Int =
            ((b[o].toInt() and 0x7F) shl 21) or
                ((b[o + 1].toInt() and 0x7F) shl 14) or
                ((b[o + 2].toInt() and 0x7F) shl 7) or
                (b[o + 3].toInt() and 0x7F)

        private fun beInt(b: ByteArray, o: Int): Int =
            ((b[o].toInt() and 0xFF) shl 24) or
                ((b[o + 1].toInt() and 0xFF) shl 16) or
                ((b[o + 2].toInt() and 0xFF) shl 8) or
                (b[o + 3].toInt() and 0xFF)

        private fun beInt24(b: ByteArray, o: Int): Int =
            ((b[o].toInt() and 0xFF) shl 16) or
                ((b[o + 1].toInt() and 0xFF) shl 8) or
                (b[o + 2].toInt() and 0xFF)

        private fun deunsynchronise(b: ByteArray): ByteArray {
            val out = ByteArray(b.size)
            var w = 0
            var i = 0
            while (i < b.size) {
                out[w++] = b[i]
                if (b[i].toInt() == 0xFF && i + 1 < b.size && b[i + 1].toInt() == 0x00) i++ // drop stuffed zero
                i++
            }
            return if (w == b.size) b else out.copyOf(w)
        }

        /** Decode one text-frame payload (encoding byte + body).
         *
         *  Round-6 item 9 / mojibake fix: trailing NUL padding used to be
         *  stripped BYTE-wise (`while b[end-1]==0 end--`). Every ASCII
         *  character in UTF-16 carries a 0x00 byte, so that loop ate the LOW
         *  byte of the LAST character — 'Thunderstruck' LE ends … 6B 00 +
         *  NUL 00 00, and three zeros got stripped, leaving a dangling 6B.
         *  An odd-length UTF-16 slice makes the charset decoder emit a
         *  trailing U+FFFD: the 'Thunderstruc\uFFFD' / 'AC/D\uFFFD'
         *  notification bug. Fix: decode the WHOLE payload and trim NULs
         *  from the decoded STRING (encoding-safe and surrogate-pair-safe —
         *  a cut can never land mid-glyph); an odd UTF-16 remainder can only
         *  be truncated padding, so it is dropped before decoding instead of
         *  reaching the decoder as a dangling half-unit. */
        private fun decodeText(b: ByteArray, off: Int, len: Int): String? {
            if (len < 2) return null
            val enc = b[off].toInt() and 0xFF
            val cs = when (enc) {
                0x00 -> Charsets.ISO_8859_1
                0x01 -> Charsets.UTF_16 // BOM-aware
                0x02 -> Charsets.UTF_16BE
                else -> Charsets.UTF_8
            }
            var dataLen = len - 1 // payload after the encoding byte
            if ((enc == 0x01 || enc == 0x02) && dataLen % 2 != 0) dataLen--
            if (dataLen <= 0) return null
            val s = String(b, off + 1, dataLen, cs).trim('\u0000').trim()
            return s.ifEmpty { null }
        }
    }
}