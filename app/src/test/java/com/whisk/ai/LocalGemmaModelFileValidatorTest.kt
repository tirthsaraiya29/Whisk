package com.whisk.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalGemmaModelFileValidatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testValidModelFileWithCorrectNameAndSize() {
        val file = tempFolder.newFile("gemma-4-E2B-it-gpu.litertlm")
        val raf = java.io.RandomAccessFile(file, "rw")
        raf.setLength(55_000_000L)
        raf.close()

        assertTrue(ModelFileValidator.isValidModelFile(file))
    }

    @Test
    fun testInvalidModelFileTooSmall() {
        val file = tempFolder.newFile("gemma-4-E2B-it-gpu.litertlm")
        val raf = java.io.RandomAccessFile(file, "rw")
        raf.setLength(10_000L)
        raf.close()

        assertFalse(ModelFileValidator.isValidModelFile(file))
    }

    @Test
    fun testArbitraryFileNameRejectedEvenIfLarge() {
        val file = tempFolder.newFile("arbitrary_payload.bin")
        val raf = java.io.RandomAccessFile(file, "rw")
        raf.setLength(60_000_000L)
        raf.close()

        assertFalse(ModelFileValidator.isValidModelFile(file))
    }

    @Test
    fun testFindModelFileInDirectory() {
        val dir = tempFolder.newFolder("models")
        val validFile = File(dir, "gemma-4-E2B-it.litertlm")
        val raf = java.io.RandomAccessFile(validFile, "rw")
        raf.setLength(60_000_000L)
        raf.close()

        val invalidFile = File(dir, "junk.tflite")
        val raf2 = java.io.RandomAccessFile(invalidFile, "rw")
        raf2.setLength(60_000_000L)
        raf2.close()

        val found = ModelFileValidator.findModelFileInDirectory(dir)
        assertEquals(validFile, found)
    }

    @Test
    fun testFindModelFileInDirectoryReturnsNullIfNoValidFile() {
        val dir = tempFolder.newFolder("empty_models")
        val found = ModelFileValidator.findModelFileInDirectory(dir)
        assertNull(found)
    }
}
