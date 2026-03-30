# kotlin-mongo-pager

![CI](https://img.shields.io/badge/CI-passing-brightgreen)
![Version](https://img.shields.io/badge/version-1.0.0-blue)

A lightweight Kotlin library for offset-based pagination on MongoDB, built on top of the official [MongoDB Kotlin Sync Driver](https://www.mongodb.com/docs/drivers/kotlin/coroutine/current/).

## Installation

Add the dependency to your `build.gradle.kts`:

```kotlin
dependencies {
    implementation("io.github.emanuelepaciolla:kotlin-mongo-pager:1.0.0")
}
```

## Usage

### Simple filter query

```kotlin
data class User(val name: String, val age: Int)
data class UserDto(val name: String)

val pager = Pager<User, UserDto>()

val page: Page<UserDto> = pager.nextPage(
    collection = usersCollection,
    filters = Filters.gte("age", 18),
    sort = Sorts.ascending("name"),
    pageNumber = 1,
    limit = 20,
    mapResults = { user -> UserDto(user.name) }
)
```

### Aggregation pipeline

```kotlin
val page: Page<UserDto> = pager.nextPage(
    collection = usersCollection,
    pipeline = listOf(
        Aggregates.match(Filters.gte("age", 18)),
        Aggregates.lookup("orders", "_id", "userId", "orders")
    ),
    pipelineFilters = Filters.gte("age", 18),
    sort = Sorts.descending("name"),
    pageNumber = 2,
    limit = 10,
    mapResults = { user -> UserDto(user.name) }
)
```

> `pipelineFilters` is a plain Bson filter used to count the total matching documents (for pagination metadata). It should reflect the same filtering logic as the pipeline's `$match` stage.

The `defaultSorting` parameter (default `false`) controls where the sort stage is inserted in the pipeline: `false` appends it, `true` prepends it.

### ClientSession (transactions)

Both overloads accept an optional `clientSession` parameter:

```kotlin
val session: ClientSession = mongoClient.startSession()

val page = pager.nextPage(
    collection = usersCollection,
    filters = Filters.empty(),
    pageNumber = 1,
    limit = 10,
    clientSession = session,
    mapResults = { user -> UserDto(user.name) }
)
```

### Limit = 0 (no limit)

Passing `limit = 0` returns all matching documents in a single page. In this case `next` is always `null`.

## Page object

Every `nextPage` call returns a `Page<T>`:

| Field        | Type      | Description                                          |
|--------------|-----------|------------------------------------------------------|
| `limit`      | `Int`     | Number of results per page (`0` = no limit)          |
| `current`    | `Int`     | Current page number (1-based)                        |
| `prev`       | `Int?`    | Previous page number, `null` if on the first page    |
| `next`       | `Int?`    | Next page number, `null` if on the last page         |
| `lastPage`   | `Int`     | Last available page number                           |
| `totalCount` | `Long`    | Total number of matching documents                   |
| `results`    | `List<T>` | Mapped result documents for this page                |

## Exceptions

`PaginationException` is thrown when:
- `limit < 0`
- `pageNumber <= 0`

## Next improvements

- **Coroutine driver support** — add a `suspend` variant of `nextPage` compatible with `mongodb-driver-kotlin-coroutine`, returning `Page<T>` from a coroutine context
- **Reactive Streams support** — add a `Publisher<Page<T>>` variant compatible with `mongodb-driver-reactivestreams`

## License

This project is licensed under the [MIT License](LICENSE).
