package io.github.emanuelepaciolla.mongopager

import com.mongodb.client.model.CountOptions
import com.mongodb.client.model.Filters.empty
import com.mongodb.kotlin.client.AggregateIterable
import com.mongodb.kotlin.client.FindIterable
import com.mongodb.kotlin.client.MongoCollection
import com.mongodb.kotlin.client.MongoCursor
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.bson.conversions.Bson
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

data class TestDocument(val id: String)

class PagerTest {

    private val pager = Pager<Any, TestDocument>()

    @Test
    fun `nextPage should throw PaginationException when limit is negative`() {
        val collection = mockk<MongoCollection<Any>>()
        val filters = mockk<Bson>()

        val exception = assertThrows(PaginationException::class.java) {
            pager.nextPage(collection, filters, pageNumber = 1, limit = -1) { TestDocument("x") }
        }
        assertThat(exception.message).isEqualTo("Limit should be at least 0")
    }

    @Test
    fun `nextPage should throw PaginationException when page is less than or equal to 0`() {
        val collection = mockk<MongoCollection<Any>>()
        val filters = mockk<Bson>()

        val exception = assertThrows(PaginationException::class.java) {
            pager.nextPage(collection, filters, pageNumber = 0, limit = 2) { TestDocument("x") }
        }
        assertThat(exception.message).isEqualTo("Page number should be at least 1")
    }

    @Test
    fun `nextPage should return the correct page of results`() {
        val collection = mockk<MongoCollection<Any>>()
        val filters = mockk<Bson>()
        val limit = 3
        val pageNumber = 2
        val totalDocuments = 25
        val result = listOf("result1", "result2", "result3")

        mockFindOperations(collection, totalDocuments, result)

        val page = pager.nextPage(collection, filters, pageNumber = pageNumber, limit = limit) { TestDocument("x") }

        assertThat(page.limit).isEqualTo(limit)
        assertThat(page.prev).isEqualTo(pageNumber - 1)
        assertThat(page.next).isEqualTo(pageNumber + 1)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(9)
    }

    @Test
    fun `nextPage should return the first page correctly`() {
        val collection = mockk<MongoCollection<Any>>()
        val filters = mockk<Bson>()
        val limit = 3
        val pageNumber = 1
        val totalDocuments = 5

        mockFindOperations(collection, totalDocuments, listOf("result1", "result2"))

        val page = pager.nextPage(collection, filters, pageNumber = pageNumber, limit = limit) { TestDocument("x") }

        assertNull(page.prev)
        assertThat(page.next).isEqualTo(pageNumber + 1)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(2)
    }

    @Test
    fun `nextPage should return the last page correctly`() {
        val collection = mockk<MongoCollection<Any>>()
        val filters = mockk<Bson>()
        val limit = 3
        val pageNumber = 2
        val totalDocuments = 5

        mockFindOperations(collection, totalDocuments, listOf("result1", "result2"))

        val page = pager.nextPage(collection, filters, pageNumber = pageNumber, limit = limit) { TestDocument("x") }

        assertNull(page.next)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(2)
    }

    @Test
    fun `nextPage should return all elements when limit is 0`() {
        val collection = mockk<MongoCollection<Any>>()
        val filters = mockk<Bson>()
        val limit = 0
        val pageNumber = 2
        val totalDocuments = 3

        mockFindOperations(collection, totalDocuments, listOf("result1", "result2", "result3"))

        val page = pager.nextPage(collection, filters, pageNumber = pageNumber, limit = limit) { TestDocument("x") }

        assertNull(page.next)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(pageNumber)
    }

    // --- Aggregation pipeline variants ---

    @Test
    fun `nextPage with aggregation should throw PaginationException when limit is negative`() {
        val collection = mockk<MongoCollection<Any>>()
        val pipelineFilters = mockk<Bson>()

        val exception = assertThrows(PaginationException::class.java) {
            pager.nextPage(
                collection = collection,
                pipeline = listOf(empty()),
                pipelineFilters = pipelineFilters,
                pageNumber = 1,
                limit = -1
            ) { TestDocument("x") }
        }
        assertThat(exception.message).isEqualTo("Limit should be at least 0")
    }

    @Test
    fun `nextPage with aggregation should throw PaginationException when page is less than or equal to 0`() {
        val collection = mockk<MongoCollection<Any>>()
        val pipelineFilters = mockk<Bson>()

        val exception = assertThrows(PaginationException::class.java) {
            pager.nextPage(
                collection = collection,
                pipeline = listOf(empty()),
                pipelineFilters = pipelineFilters,
                pageNumber = 0,
                limit = 2
            ) { TestDocument("x") }
        }
        assertThat(exception.message).isEqualTo("Page number should be at least 1")
    }

    @Test
    fun `nextPage with aggregation should return the correct page of results`() {
        val collection = mockk<MongoCollection<Any>>()
        val pipelineFilters = mockk<Bson>()
        val limit = 3
        val pageNumber = 2
        val totalDocuments = 25

        mockAggregateOperations(collection, totalDocuments, listOf("result1", "result2", "result3"))

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(empty()),
            pipelineFilters = pipelineFilters,
            pageNumber = pageNumber,
            limit = limit
        ) { TestDocument("x") }

        assertThat(page.limit).isEqualTo(limit)
        assertThat(page.prev).isEqualTo(pageNumber - 1)
        assertThat(page.next).isEqualTo(pageNumber + 1)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(9)
    }

    @Test
    fun `nextPage with aggregation should return the first page correctly`() {
        val collection = mockk<MongoCollection<Any>>()
        val pipelineFilters = mockk<Bson>()
        val limit = 3
        val pageNumber = 1
        val totalDocuments = 5

        mockAggregateOperations(collection, totalDocuments, listOf("result1", "result2"))

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(empty()),
            pipelineFilters = pipelineFilters,
            pageNumber = pageNumber,
            limit = limit
        ) { TestDocument("x") }

        assertNull(page.prev)
        assertThat(page.next).isEqualTo(pageNumber + 1)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(2)
    }

    @Test
    fun `nextPage with aggregation should return the last page correctly`() {
        val collection = mockk<MongoCollection<Any>>()
        val pipelineFilters = mockk<Bson>()
        val limit = 3
        val pageNumber = 2
        val totalDocuments = 5

        mockAggregateOperations(collection, totalDocuments, listOf("result1", "result2"))

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(empty()),
            pipelineFilters = pipelineFilters,
            pageNumber = pageNumber,
            limit = limit
        ) { TestDocument("x") }

        assertNull(page.next)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(2)
    }

    @Test
    fun `nextPage with aggregation should return all elements when limit is 0`() {
        val collection = mockk<MongoCollection<Any>>()
        val pipelineFilters = mockk<Bson>()
        val limit = 0
        val pageNumber = 2
        val totalDocuments = 3

        mockAggregateOperations(collection, totalDocuments, listOf("result1", "result2", "result3"))

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(empty()),
            pipelineFilters = pipelineFilters,
            pageNumber = pageNumber,
            limit = limit
        ) { TestDocument("x") }

        assertNull(page.next)
        assertThat(page.current).isEqualTo(pageNumber)
        assertThat(page.totalCount).isEqualTo(totalDocuments.toLong())
        assertThat(page.lastPage).isEqualTo(pageNumber)
    }

    // --- Helpers ---

    private fun mockFindOperations(collection: MongoCollection<Any>, totalDocuments: Int, result: List<Any>) {
        val findIterable = mockk<FindIterable<Any>>()
        val mongoCursor = mockk<MongoCursor<Any>>()
        every { collection.countDocuments(any(), any<CountOptions>()) } returns totalDocuments.toLong()
        every { findIterable.cursor() } returns mongoCursor
        every { collection.find(any<Bson>()) } returns findIterable
        every { collection.find(any(), any()) } returns findIterable
        every { findIterable.sort(any()) } returns findIterable
        every { findIterable.skip(any()) } returns findIterable
        every { findIterable.limit(any()) } returns findIterable
        every { findIterable.toList() } returns result
        every { mongoCursor.next() } returnsMany result
    }

    private fun mockAggregateOperations(collection: MongoCollection<Any>, totalDocuments: Int, result: List<Any>) {
        val aggregateIterable = mockk<AggregateIterable<Any>>()
        val mongoCursor = mockk<MongoCursor<Any>>()
        every { collection.countDocuments(any(), any<CountOptions>()) } returns totalDocuments.toLong()
        every { aggregateIterable.cursor() } returns mongoCursor
        every { collection.aggregate(any<List<Bson>>()) } returns aggregateIterable
        every { aggregateIterable.toList() } returns result
        every { mongoCursor.next() } returnsMany result
    }
}
