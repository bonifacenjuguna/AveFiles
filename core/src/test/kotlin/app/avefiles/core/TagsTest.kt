package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagsTest {
    private val book = TagBook().add(1, "School", 0).add(2, "Work", 3)

    @Test fun namesAreTidiedAndNeverRepeat() {
        assertEquals("Home work", book.add(3, "  Home \n work ", 1).tag(3)!!.name)
        assertEquals(TagProblem.TAKEN, book.problem("school"))
        assertNull(book.problem("School", except = 1))
        assertEquals(TagProblem.EMPTY, book.problem("   "))
        assertEquals(book, book.add(3, "WORK", 1))
        assertEquals(TagBook.MAX_NAME, book.add(3, "x".repeat(90), 1).tag(3)!!.name.length)
    }

    @Test fun markingAndDeleting() {
        val marked = book.mark(listOf("/s/a.pdf", "/s/b"), 1, true).mark(listOf("/s/a.pdf"), 2, true)
        assertEquals(listOf("School", "Work"), marked.of("/s/a.pdf").map { it.name })
        assertEquals(2, marked.paths(1).size)
        assertTrue(marked.mark(listOf("/s/b"), 1, false).of("/s/b").isEmpty())
        val without = marked.delete(1)
        assertEquals(mapOf("/s/a.pdf" to setOf(2L)), without.files)
    }

    @Test fun tagsFollowMovedFoldersAndSwaps() {
        val marked = book.mark(listOf("/s/dir/a", "/s/dir2/b"), 1, true)
        val moved = marked.moved(listOf("/s/dir" to "/s/new"))
        assertEquals(setOf("/s/new/a", "/s/dir2/b"), moved.files.keys)
        val two = book.mark(listOf("/a"), 1, true).mark(listOf("/b"), 2, true).moved(listOf("/a" to "/b", "/b" to "/a"))
        assertEquals(setOf(1L), two.idsOf("/b"))
        assertEquals(setOf(2L), two.idsOf("/a"))
    }

    @Test fun aMovedFileDoesNotInheritOldTags() {
        val marked = book.mark(listOf("/old/a"), 2, true).mark(listOf("/x/a"), 1, true)
        assertEquals(mapOf("/old/a" to setOf(1L)), marked.moved(listOf("/x/a" to "/old/a")).files)
        assertTrue(book.mark(listOf("/old/a"), 2, true).moved(listOf("/x/plain" to "/old/a")).files.isEmpty())
    }

    @Test fun forgettingCoversWhatWasInside() {
        val marked = book.mark(listOf("/s/dir", "/s/dir/a", "/s/dirt"), 1, true)
        assertEquals(setOf("/s/dirt"), marked.forget(listOf("/s/dir")).files.keys)
    }

    @Test fun savingTwiceRenamesInsteadOfRepeating() {
        val one = book.save(SavedSearch(10, "Bills", query = "bill"))
        val two = one.save(SavedSearch(11, "Invoices", query = " BILL "))
        assertEquals(1, two.searches.size)
        assertEquals("Invoices", two.searches.single().name)
        assertEquals(book, book.save(SavedSearch(12, "Everything")))
    }

    @Test fun deletingATagDropsSearchesThatOnlyAskedForIt() {
        val saved = book.save(SavedSearch(10, "A", tags = setOf(1L))).save(SavedSearch(11, "B", query = "x", tags = setOf(1L)))
        assertEquals(listOf("B"), saved.delete(1).searches.map { it.name })
    }

    @Test fun everyFilledPartMustMatch() {
        val now = 100 * 86_400_000L
        val search = SavedSearch(1, "n", query = "report .pdf", kind = FileKind.DOCUMENT, tags = setOf(2L), folder = "/s/Docs", days = 30)
        assertTrue(search.matches("/s/Docs/x/Report 1.PDF", "Report 1.PDF", now - 1, setOf(2L), now))
        assertFalse(search.matches("/s/Docs2/report.pdf", "report.pdf", now, setOf(2L), now))
        assertFalse(search.matches("/s/Docs/report.pdf", "report.pdf", now, emptySet(), now))
        assertFalse(search.matches("/s/Docs/report.txt", "report.txt", now, setOf(2L), now))
        assertFalse(search.matches("/s/Docs/report.pdf", "report.pdf", now - 31 * 86_400_000L, setOf(2L), now))
    }

    @Test fun savedTextSurvivesOddNamesAndDamage() {
        val full = book.mark(listOf("/s/odd\tname\nwith\\slash"), 1, true)
            .save(SavedSearch(5, "Tab\there", query = "a\\tb", kind = FileKind.AUDIO, tags = setOf(2L), folder = "/s", days = 7))
        assertEquals(full, TagBook.decode(full.encode()))
        assertEquals(full, TagBook.decode("rubbish\n" + full.encode() + "F\t/x\t99\nT\tbad\n"))
        assertEquals(TagBook(), TagBook.decode(""))
    }
}
