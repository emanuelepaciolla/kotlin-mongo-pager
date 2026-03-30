package io.github.emanuelepaciolla.mongopager

import com.mongodb.client.model.Aggregates
import com.mongodb.client.model.Filters
import com.mongodb.client.model.Sorts
import com.mongodb.kotlin.client.MongoClient
import com.mongodb.kotlin.client.MongoCollection
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.testcontainers.containers.MongoDBContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName

data class ItemDto(val name: String, val score: Int)

@Testcontainers
class PagerIntegrationTest {

    companion object {
        @Container
        @JvmStatic
        val mongo = MongoDBContainer(DockerImageName.parse("mongo:7.0"))
    }

    private lateinit var client: MongoClient
    private lateinit var collection: MongoCollection<Document>
    private val pager = Pager<Document, ItemDto>()

    @BeforeEach
    fun setUp() {
        client = MongoClient.create(mongo.connectionString)
        collection = client.getDatabase("testdb").getCollection("items")
    }

    @AfterEach
    fun tearDown() {
        collection.drop()
        client.close()
    }

    // =========================================================================
    // Simple filter query
    // =========================================================================

    @Test
    fun `nextPage with filter should return correct page metadata and results`() {
        insertItems("alpha", "beta", "gamma", "delta", "epsilon")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            sort = Sorts.ascending("score"),
            pageNumber = 2,
            limit = 2,
            mapResults = ::mapItem
        )

        assertThat(page.totalCount).isEqualTo(5)
        assertThat(page.current).isEqualTo(2)
        assertThat(page.prev).isEqualTo(1)
        assertThat(page.next).isEqualTo(3)
        assertThat(page.lastPage).isEqualTo(3)
        assertThat(page.limit).isEqualTo(2)
        assertThat(page.results).hasSize(2)
        assertThat(page.results.map { it.name }).containsExactly("gamma", "delta")
    }

    @Test
    fun `nextPage with filter should return null prev on first page`() {
        insertItems("a", "b", "c")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            pageNumber = 1,
            limit = 2,
            mapResults = ::mapItem
        )

        assertNull(page.prev)
        assertThat(page.next).isEqualTo(2)
        assertThat(page.current).isEqualTo(1)
    }

    @Test
    fun `nextPage with filter should return null next on last page`() {
        insertItems("a", "b", "c")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            pageNumber = 2,
            limit = 2,
            mapResults = ::mapItem
        )

        assertNull(page.next)
        assertThat(page.prev).isEqualTo(1)
        assertThat(page.lastPage).isEqualTo(2)
    }

    @Test
    fun `nextPage with filter should return empty results when page is beyond last`() {
        insertItems("a", "b")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            pageNumber = 99,
            limit = 2,
            mapResults = ::mapItem
        )

        assertThat(page.results).isEmpty()
        assertThat(page.totalCount).isEqualTo(2)
        assertNull(page.next)
    }

    @Test
    fun `nextPage with filter should return empty results on empty collection`() {
        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            pageNumber = 1,
            limit = 10,
            mapResults = ::mapItem
        )

        assertThat(page.results).isEmpty()
        assertThat(page.totalCount).isEqualTo(0)
        assertNull(page.prev)
        assertNull(page.next)
    }

    @Test
    fun `nextPage with filter limit=1 should paginate one document at a time`() {
        insertItems("x", "y", "z")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            sort = Sorts.ascending("score"),
            pageNumber = 2,
            limit = 1,
            mapResults = ::mapItem
        )

        assertThat(page.results).hasSize(1)
        assertThat(page.results.first().name).isEqualTo("y")
        assertThat(page.lastPage).isEqualTo(3)
    }

    @Test
    fun `nextPage with filter limit=0 should return all documents`() {
        insertItems("a", "b", "c", "d", "e")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            pageNumber = 1,
            limit = 0,
            mapResults = ::mapItem
        )

        assertThat(page.results).hasSize(5)
        assertNull(page.next)
    }

    @Test
    fun `nextPage with filter should apply mapResults correctly`() {
        insertItems("mapped-item")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            pageNumber = 1,
            limit = 10,
            mapResults = { doc ->
                ItemDto(
                    name = doc.getString("name").uppercase(),
                    score = doc.getInteger("score") * 10
                )
            }
        )

        assertThat(page.results).hasSize(1)
        assertThat(page.results.first().name).isEqualTo("MAPPED-ITEM")
        assertThat(page.results.first().score).isEqualTo(10)
    }

    @Test
    fun `nextPage with filter should respect sort order`() {
        insertItems("charlie", "alice", "bob")

        val page = pager.nextPage(
            collection = collection,
            filters = Filters.empty(),
            sort = Sorts.ascending("name"),
            pageNumber = 1,
            limit = 3,
            mapResults = ::mapItem
        )

        assertThat(page.results.map { it.name }).containsExactly("alice", "bob", "charlie")
    }

    @Test
    fun `nextPage with filter should work inside a clientSession`() {
        insertItems("session-item-1", "session-item-2", "session-item-3")

        val session = client.startSession()
        try {
            val page = pager.nextPage(
                collection = collection,
                filters = Filters.empty(),
                pageNumber = 1,
                limit = 10,
                clientSession = session,
                mapResults = ::mapItem
            )

            assertThat(page.totalCount).isEqualTo(3)
            assertThat(page.results).hasSize(3)
        } finally {
            session.close()
        }
    }

    // =========================================================================
    // Aggregation pipeline
    // =========================================================================

    @Test
    fun `nextPage with aggregation should return correct page metadata and results`() {
        insertItems("alpha", "beta", "gamma", "delta", "epsilon")

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(
                Aggregates.match(Filters.empty()),
                Aggregates.sort(Sorts.ascending("score"))
            ),
            pipelineFilters = Filters.empty(),
            pageNumber = 2,
            limit = 2,
            mapResults = ::mapItem
        )

        assertThat(page.totalCount).isEqualTo(5)
        assertThat(page.current).isEqualTo(2)
        assertThat(page.prev).isEqualTo(1)
        assertThat(page.next).isEqualTo(3)
        assertThat(page.lastPage).isEqualTo(3)
        assertThat(page.results).hasSize(2)
        assertThat(page.results.map { it.name }).containsExactly("gamma", "delta")
    }

    @Test
    fun `nextPage with aggregation should return null prev on first page`() {
        insertItems("a", "b", "c")

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(Aggregates.match(Filters.empty())),
            pipelineFilters = Filters.empty(),
            pageNumber = 1,
            limit = 2,
            mapResults = ::mapItem
        )

        assertNull(page.prev)
        assertThat(page.next).isEqualTo(2)
    }

    @Test
    fun `nextPage with aggregation should return null next on last page`() {
        insertItems("a", "b", "c")

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(Aggregates.match(Filters.empty())),
            pipelineFilters = Filters.empty(),
            pageNumber = 2,
            limit = 2,
            mapResults = ::mapItem
        )

        assertNull(page.next)
        assertThat(page.lastPage).isEqualTo(2)
    }

    @Test
    fun `nextPage with aggregation should return empty results on empty collection`() {
        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(Aggregates.match(Filters.empty())),
            pipelineFilters = Filters.empty(),
            pageNumber = 1,
            limit = 10,
            mapResults = ::mapItem
        )

        assertThat(page.results).isEmpty()
        assertThat(page.totalCount).isEqualTo(0)
    }

    @Test
    fun `nextPage with aggregation should respect sort injected via sort parameter`() {
        insertItems("charlie", "alice", "bob")

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(Aggregates.match(Filters.empty())),
            pipelineFilters = Filters.empty(),
            sort = Sorts.ascending("name"),
            defaultSorting = true,
            pageNumber = 1,
            limit = 3,
            mapResults = ::mapItem
        )

        assertThat(page.results.map { it.name }).containsExactly("alice", "bob", "charlie")
    }

    @Test
    fun `nextPage with aggregation should apply mapResults correctly`() {
        insertItems("pipeline-item")

        val page = pager.nextPage(
            collection = collection,
            pipeline = listOf(Aggregates.match(Filters.empty())),
            pipelineFilters = Filters.empty(),
            pageNumber = 1,
            limit = 10,
            mapResults = { doc ->
                ItemDto(
                    name = doc.getString("name").uppercase(),
                    score = doc.getInteger("score") * 5
                )
            }
        )

        assertThat(page.results).hasSize(1)
        assertThat(page.results.first().name).isEqualTo("PIPELINE-ITEM")
        assertThat(page.results.first().score).isEqualTo(5)
    }

    @Test
    fun `nextPage with aggregation should work inside a clientSession`() {
        insertItems("s1", "s2", "s3")

        val session = client.startSession()
        try {
            val page = pager.nextPage(
                collection = collection,
                pipeline = listOf(Aggregates.match(Filters.empty())),
                pipelineFilters = Filters.empty(),
                pageNumber = 1,
                limit = 10,
                clientSession = session,
                mapResults = ::mapItem
            )

            assertThat(page.totalCount).isEqualTo(3)
            assertThat(page.results).hasSize(3)
        } finally {
            session.close()
        }
    }

    // --- helpers ---

    private fun insertItems(vararg names: String) {
        names.forEachIndexed { index, name ->
            collection.insertOne(Document("name", name).append("score", index + 1))
        }
    }

    private fun mapItem(doc: Document) = ItemDto(
        name = doc.getString("name"),
        score = doc.getInteger("score")
    )
}
