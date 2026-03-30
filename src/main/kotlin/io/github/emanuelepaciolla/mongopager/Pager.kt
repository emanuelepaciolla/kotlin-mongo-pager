package io.github.emanuelepaciolla.mongopager

import com.mongodb.kotlin.client.ClientSession
import com.mongodb.kotlin.client.MongoCollection
import org.bson.conversions.Bson
import kotlin.math.ceil

class Pager<D : Any, T : Any> {

    /**
     * Get the next page of results using a simple filter query.
     *
     * @param collection the MongoDB collection to query
     * @param filters the filters to apply
     * @param sort the sort to apply
     * @param pageNumber the page number (1-based, defaults to 1)
     * @param limit the number of results per page (0 = no limit, defaults to 0)
     * @param clientSession optional MongoDB client session (for transactions)
     * @param mapResults function to map each document to the result type
     * @return a [Page] containing the results and pagination metadata
     * @throws PaginationException if limit < 0 or pageNumber < 1
     */
    fun nextPage(
        collection: MongoCollection<D>,
        filters: Bson,
        sort: Bson? = null,
        pageNumber: Int?,
        limit: Int?,
        clientSession: ClientSession? = null,
        mapResults: (D) -> T
    ): Page<T> {
        validateLimitAndPageNumber(limit = limit, pageNumber = pageNumber)

        val currentPage = pageNumber ?: 1
        val currentLimit = limit ?: 0
        val totalDocuments = collection.countDocuments(clientSession, filters)
        val result = collection
            .find(clientSession, filters)
            .sort(sort = sort)
            .skip((currentPage - 1) * currentLimit)
            .limit(currentLimit)
            .toList()

        return resultToList(
            currentPage = currentPage,
            currentLimit = currentLimit,
            totalDocuments = totalDocuments,
            result = result,
            mapResults = mapResults
        )
    }

    /**
     * Get the next page of results using an aggregation pipeline.
     *
     * @param collection the MongoDB collection to query
     * @param pipeline the aggregation pipeline stages (filters, lookups, projections, etc.)
     * @param pipelineFilters a plain filter used to count the total number of matching documents
     * @param sort the sort to apply (added as a pipeline stage)
     * @param defaultSorting if true, the sort stage is prepended to the pipeline instead of appended
     * @param pageNumber the page number (1-based, defaults to 1)
     * @param limit the number of results per page (0 = no limit, defaults to 0)
     * @param clientSession optional MongoDB client session (for transactions)
     * @param mapResults function to map each document to the result type
     * @return a [Page] containing the results and pagination metadata
     * @throws PaginationException if limit < 0 or pageNumber < 1
     */
    fun nextPage(
        collection: MongoCollection<D>,
        pipeline: List<Bson>,
        pipelineFilters: Bson,
        sort: Bson? = null,
        defaultSorting: Boolean = false,
        pageNumber: Int?,
        limit: Int?,
        clientSession: ClientSession? = null,
        mapResults: (D) -> T
    ): Page<T> {
        validateLimitAndPageNumber(limit = limit, pageNumber = pageNumber)

        val currentPage = pageNumber ?: 1
        val currentLimit = limit ?: 0

        val totalDocuments = collection.countDocuments(clientSession, pipelineFilters)
        val result = collection
            .aggregate(
                clientSession = clientSession,
                pipeline = pipeline,
                sort = sort,
                defaultSorting = defaultSorting,
                skip = (currentPage - 1) * currentLimit,
                limit = currentLimit
            ).toList()

        return resultToList(
            currentPage = currentPage,
            currentLimit = currentLimit,
            totalDocuments = totalDocuments,
            result = result,
            mapResults = mapResults
        )
    }

    private fun validateLimitAndPageNumber(limit: Int?, pageNumber: Int?) {
        if (limit != null && limit < 0) throw PaginationException("Limit should be at least 0")
        if (pageNumber != null && pageNumber <= 0) throw PaginationException("Page number should be at least 1")
    }

    private fun resultToList(
        currentPage: Int,
        currentLimit: Int,
        totalDocuments: Long,
        result: List<D>,
        mapResults: (D) -> T
    ): Page<T> {
        val lastPage = if (currentLimit != 0) ceil(totalDocuments.toDouble().div(currentLimit)).toInt() else currentPage
        return Page(
            limit = currentLimit,
            prev = if (currentPage > 1) currentPage - 1 else null,
            next = if (currentLimit == 0) null else if (currentPage * currentLimit < totalDocuments) currentPage + 1 else null,
            current = currentPage,
            totalCount = totalDocuments,
            lastPage = lastPage,
            results = result.map { mapResults(it) }
        )
    }
}
