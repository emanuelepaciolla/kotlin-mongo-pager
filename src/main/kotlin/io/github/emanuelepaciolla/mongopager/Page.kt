package io.github.emanuelepaciolla.mongopager

data class Page<T>(
    val limit: Int,
    val prev: Int? = null,
    val next: Int? = null,
    val current: Int = 1,
    val totalCount: Long = 0,
    val lastPage: Int = 0,
    val results: List<T> = emptyList()
)
