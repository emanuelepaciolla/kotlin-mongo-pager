package io.github.emanuelepaciolla.mongopager

import com.mongodb.client.model.Aggregates
import com.mongodb.client.model.Filters
import com.mongodb.kotlin.client.AggregateIterable
import com.mongodb.kotlin.client.ClientSession
import com.mongodb.kotlin.client.FindIterable
import com.mongodb.kotlin.client.MongoCollection
import org.bson.conversions.Bson

internal fun <T : Any> MongoCollection<T>.countDocuments(
    clientSession: ClientSession?,
    filter: Bson = Filters.empty()
): Long {
    return if (clientSession == null) {
        this.countDocuments(filter)
    } else {
        this.countDocuments(clientSession, filter)
    }
}

internal fun <T : Any> MongoCollection<T>.find(
    clientSession: ClientSession?,
    filter: Bson = Filters.empty(),
    sort: Bson = Filters.empty(),
    limit: Int = 0,
    skip: Int = 0
): FindIterable<T> {
    var findIterable = if (clientSession != null) {
        this.find(clientSession, filter)
    } else {
        this.find(filter)
    }
    if (limit > 0) findIterable = findIterable.limit(limit)
    if (skip > 0) findIterable = findIterable.skip(skip)
    return findIterable.sort(sort)
}

internal fun <T : Any> MongoCollection<T>.aggregate(
    clientSession: ClientSession?,
    pipeline: List<Bson>,
    sort: Bson? = null,
    defaultSorting: Boolean = false,
    limit: Int = 0,
    skip: Int = 0
): AggregateIterable<T> {
    val mutablePipeline = mutableListOf<Bson>()
    mutablePipeline.addAll(pipeline)

    if (sort != null) {
        if (defaultSorting) {
            mutablePipeline.add(0, Aggregates.sort(sort))
        } else {
            mutablePipeline.add(Aggregates.sort(sort))
        }
    }
    if (skip > 0) mutablePipeline.add(Aggregates.skip(skip))
    if (limit > 0) mutablePipeline.add(Aggregates.limit(limit))

    return if (clientSession != null) this.aggregate(
        clientSession,
        mutablePipeline
    ) else this.aggregate(mutablePipeline)
}
