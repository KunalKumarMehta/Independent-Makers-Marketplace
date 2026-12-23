# Independent Makers Marketplace

REST API for a directory of sellers and a catalog of their products. Spring Boot 4.1, Spring Data JPA and PostgreSQL.

It has the SellerProfile and Product modules from Lab 02, extended with request validation, pagination and central error handling. Prices, stock, carts, orders and authentication are not part of it.

## Setup

You need Java 17 or newer and Docker. Maven comes with the wrapper.

```sh
docker compose up -d --wait   # PostgreSQL 17 on localhost:5433
./mvnw spring-boot:run        # http://localhost:8080
./mvnw test                   # needs the database, leaves no rows behind
```

### Database

Hibernate creates the tables on the first start and keeps existing data after that. The data lives in a Docker volume, so it survives restarts of the app and of the database. `docker compose down` keeps the volume. `docker compose down -v` deletes it.

The defaults match `compose.yaml` and are for local development only. To change them, set environment variables or put them in a `.env` file in this folder. The file is gitignored, and both the app and Docker Compose read it. Write the values without quotes, for example `DB_PASSWORD=secret`: Compose removes quotes, but the app keeps them. Use only letters and digits in `DB_USERNAME` and `DB_PASSWORD`, because Compose and the app read characters such as `$` differently.

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/marketplace` |
| `DB_USERNAME` | `marketplace` |
| `DB_PASSWORD` | `marketplace` |
| `SERVER_ADDRESS` | `127.0.0.1` (the API has no login, so only this machine can reach it) |

PostgreSQL uses the username and password only when it creates the volume. To change them later, run `docker compose down -v` first.

To use your own PostgreSQL server, create an empty database and set the three `DB_` variables.

| Table | Content |
|---|---|
| `seller_profiles` | Profiles. `email` is unique. |
| `seller_profile_tags` | Maker categories, one row per tag |
| `products` | Listings. `owner_id` is a foreign key to `seller_profiles`. |
| `product_tags` | Category tags, one row per tag |

## Endpoints

| Method | Path | Success | Errors |
|---|---|---|---|
| POST | `/api/profiles` | 201 | 400, 409 |
| GET | `/api/profiles` | 200 | 400 |
| GET | `/api/profiles/{id}` | 200 | 400, 404 |
| PUT | `/api/profiles/{id}` | 200 | 400, 404, 409 |
| PATCH | `/api/profiles/{id}` | 200 | 400, 404, 409 |
| GET | `/api/profiles/search?tag=ceramics` | 200 | 400 |
| POST | `/api/listings` | 201 | 400, 404 (owner) |
| GET | `/api/listings` | 200 | 400 |
| GET | `/api/listings/{id}` | 200 | 400, 404 |
| PUT | `/api/listings/{id}` | 200 | 400, 404 (listing or owner) |
| PATCH | `/api/listings/{id}` | 200 | 400, 404 (listing or owner) |
| GET | `/api/listings/search?tag=drinkware` | 200 | 400 |
| GET | `/api/listings/by-owner/{ownerId}` | 200 | 400, 404 (owner) |

400 is invalid input, 404 a missing record or owner, 409 an email that another profile uses.

### Pagination

The five GET routes that return a collection (both lists, both searches and `by-owner`) accept `page` (from 0, default 0) and `size` (1 to 100, default 10). Results are sorted by ID.

```sh
curl 'localhost:8080/api/profiles/search?tag=ceramics&page=0&size=5'
```

```json
{"content":[{"id":1,"shopName":"Clay Studio","email":"clay@example.test","description":"Makes ceramic kitchenware","tags":["ceramics"]}],"page":0,"size":5,"totalElements":1,"totalPages":1,"first":true,"last":true}
```

A page after the last one is a 200 with empty `content` and the correct totals. Without any matches, `totalPages` is 0 and `first` and `last` are both true.

### Errors

Every error that reaches Spring MVC has the same JSON body. Requests refused earlier do not: Tomcat answers a malformed URL (such as an unencoded `[`) or an oversized header with an HTML 400, and TRACE gets Spring Boot's own 405 body.

`errors` maps field or parameter names to messages and is `{}` when the error is not about a field.

```json
{"status":400,"message":"Validation failed","path":"/api/profiles","errors":{"email":"must be a well-formed email address","tags[1]":"must not be blank"}}
```

`GlobalExceptionHandler` builds them. An unexpected exception is a 500 with the message `Internal server error`; the cause is only in the server log. Errors from Spring itself, such as 405, 406 and 415, keep their status.

### Examples

The examples use ID 1. Replace it with the `id` from your own create responses: running the tests uses up IDs, so the first one can be higher.

Create a profile:

```sh
curl -X POST localhost:8080/api/profiles -H 'Content-Type: application/json' -d '{
  "shopName": "Clay Studio",
  "email": "clay@example.test",
  "description": "Makes ceramic kitchenware",
  "tags": ["ceramics"]
}'
```

```json
{"id":1,"shopName":"Clay Studio","email":"clay@example.test","description":"Makes ceramic kitchenware","tags":["ceramics"]}
```

Create a listing under it. `ownerId` is the ID of the profile:

```sh
curl -X POST localhost:8080/api/listings -H 'Content-Type: application/json' -d '{
  "name": "Glazed tea mug",
  "description": "Handmade blue stoneware mug",
  "tags": ["drinkware"],
  "ownerId": 1
}'
```

```json
{"id":1,"name":"Glazed tea mug","description":"Handmade blue stoneware mug","tags":["drinkware"],"ownerId":1}
```

Find both by tag, then get the listing through its owner:

```sh
curl 'localhost:8080/api/profiles/search?tag=CERAMICS'
curl 'localhost:8080/api/listings/search?tag=Drinkware'
curl localhost:8080/api/listings/by-owner/1
```

Change one field, then replace everything:

```sh
curl -X PATCH localhost:8080/api/listings/1 -H 'Content-Type: application/json' \
  -d '{"description": "Blue stoneware mug, 300 ml"}'

curl -X PUT localhost:8080/api/listings/1 -H 'Content-Type: application/json' \
  -d '{"name": "Tea mug", "description": "Blue mug", "tags": ["drinkware", "mugs"], "ownerId": 1}'
```

## DTO decisions

Controllers accept and return only DTOs. The services map them to and from the entities.

| | Create | Replace (PUT) | Patch | Response |
|---|---|---|---|---|
| SellerProfile | `shopName`, `email`, `description`, `tags`, all required | the same, all required | the same, all optional | the same and `id` |
| Product | `name`, `description`, `tags`, `ownerId`, all required | the same, all required | the same, all optional | the same and `id` |

| Field | Rule |
|---|---|
| `shopName`, `name` | 2 to 100 characters |
| `email` | Valid address, at most 254 characters |
| `description` | 5 to 1000 characters |
| `tags` | 0 to 10 tags of 1 to 40 characters |
| `ownerId`, IDs in the path | Positive integer |
| `tag` in a search | Required, 1 to 40 characters |

- **Spaces** around names, descriptions and tags, including Unicode spaces such as the no-break space, are removed before the length is checked. The search `tag` is trimmed in the same way. An email with spaces around it is a 400.
- **PUT** takes the full editable state. A missing or null field is a 400, so a client cannot clear a field by accident.
- **PATCH** changes only the fields that are sent. **An explicit `null` is a 400.** `{}` is valid and changes nothing. `"tags": []` removes all tags. The PATCH DTOs are classes and not records, because Jackson gives a record `null` for an omitted field too.
- **Tags** are replaced as a whole by PUT and PATCH. They keep their letter case. Search compares the complete tag and ignores case.
- **The owner of a listing** is part of its replaceable state, so PUT needs `ownerId`. PUT and PATCH can move a listing to another existing profile. In Lab 02 the owner was fixed.
- **IDs** are generated. An `id` in a request body is ignored, like any other unknown field.
- **Emails** are stored in lower case. The unique constraint then also rejects an email that differs only in case, even when two requests arrive at the same time.
- **Overlapping updates** of one record run one after the other (row lock), so two PATCH requests on different fields both keep their change.
- Text with a NUL character (`\u0000`) or half of a surrogate pair (a broken emoji) is a 400, because PostgreSQL cannot store it.

## Verification

`./mvnw test` runs 95 tests against PostgreSQL. All pass.

| Check | Result | Where |
|---|---|---|
| Create, list, get, replace, patch, search in both modules | Pass | `ApiIntegrationTests` |
| GET responses contain exactly the DTO fields | Pass | `readsReturnTheDtoFields` |
| PUT replaces every field, keeps the ID | Pass | `putReplacesEveryFieldButTheId` |
| PATCH of one field keeps the rest, `{}` changes nothing | Pass | `patchChangesOnlySentFields`, `emptyPatchChangesNothing` |
| Mixed-case search, whole tag only, no duplicates, no results | Pass | `searchMatchesWholeTagInAnyCaseAndReturnsEachRecordOnce` |
| Listings of an owner, of an owner without listings, of an unknown owner | Pass | `listingsAreFoundThroughTheirOwner` |
| Invalid POST, PUT and PATCH bodies are a 400 that names the field, and change nothing | Pass | `invalidBodiesAreRejectedAndChangeNothing`, `lengthsAreCheckedAfterTrimming` |
| POST and PUT store trimmed text, in both modules | Pass | `postAndPutStoreTrimmedText` |
| Invalid IDs, tags, `page` and `size` are a 400 | Pass | `invalidParametersAreRejected`, `allCollectionsArePaged` |
| All five paged routes: every record once, in ID order, correct totals, out-of-range page | Pass | `allCollectionsArePaged` |
| A collection without matches | Pass | `collectionsWithoutMatchesAreFirstAndLastPage` |
| A record with two matching tags is counted once | Pass | `searchCountsARecordOnceWhenTwoOfItsTagsMatch` |
| Same error body for 400, 404, 405, 406 and 415 | Pass | `errorsHaveTheSameShape` |
| A write whose `Accept` header excludes JSON in UTF-8 is a 406 and changes nothing | Pass | `writeThatDoesNotAcceptJsonChangesNothing` |
| Undecodable query string is a 400, multipart body or wildcard `Content-Type` a 415, on the real server | Pass | `HttpServerTests` |
| Simulated unexpected exception: safe 500, cause in the log | Pass | `GlobalExceptionHandlerTests` |
| Lists stay in ID order after an update | Pass | `listsStayInIdOrderAfterAnUpdate` |
| Missing record or owner is a 404 | Pass | `missingRecordsAndOwnersAreNotFound` |
| Duplicate email is a 409 in any case | Pass | `emailOfAnotherProfileIsRejectedInAnyCase` |
| Concurrent creates with one email: one succeeds, the rest are a 409 | Pass | `ConcurrencyTests` |
| Concurrent patches of one record keep each other's changes | Pass | `ConcurrencyTests` |
| Concurrent replaces of one record all succeed | Pass | `ConcurrencyTests` |
| A read during updates never mixes old and new values | Pass | `ConcurrencyTests` |
| Records survive a restart | Pass | By hand: created the sample, restarted the app, read both records again |

### Postman

Import `postman/Independent-Makers-Marketplace.postman_collection.json` and run the folders in order against a running app. It has 52 requests: the sample walkthrough, both modules, paging on all five routes and the error cases. Every request checks its status code and body. It creates new emails on each run, so you can run it again.
