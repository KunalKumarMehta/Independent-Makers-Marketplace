# Independent Makers Marketplace

REST API for a directory of sellers and a catalog of their products. Spring Boot 4.1, Spring Data JPA and PostgreSQL.

This is Lab 02: the SellerProfile and Product modules. Prices, stock, carts, orders, authentication, pagination and a global error handler are not part of it.

## Setup

You need Java 17 or newer and Docker. Maven comes with the wrapper.

```sh
docker compose up -d --wait   # PostgreSQL 17 on localhost:5433
./mvnw spring-boot:run        # http://localhost:8080
./mvnw test                   # needs the database, leaves no rows behind
```

### Database

Hibernate creates the tables on the first start and keeps existing data after that. The data lives in a Docker volume, so it survives restarts of the app and of the database. `docker compose down` keeps the volume. `docker compose down -v` deletes it.

The defaults match `compose.yaml` and are for local development only. To change them, set environment variables or put them in a `.env` file in this folder. The file is gitignored, and both the app and Docker Compose read it. Write the values without quotes, for example `DB_PASSWORD=secret`: Compose removes quotes, but the app keeps them.

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/marketplace` |
| `DB_USERNAME` | `marketplace` |
| `DB_PASSWORD` | `marketplace` |

PostgreSQL uses the username and password only when it creates the volume. To change them later, run `docker compose down -v` first.

To use your own PostgreSQL server, create an empty database and set all three variables.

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
| GET | `/api/profiles` | 200 | |
| GET | `/api/profiles/{id}` | 200 | 400, 404 |
| PUT | `/api/profiles/{id}` | 200 | 400, 404, 409 |
| PATCH | `/api/profiles/{id}` | 200 | 400, 404, 409 |
| GET | `/api/profiles/search?tag=ceramics` | 200 | 400 |
| POST | `/api/listings` | 201 | 400, 404 (owner) |
| GET | `/api/listings` | 200 | |
| GET | `/api/listings/{id}` | 200 | 400, 404 |
| PUT | `/api/listings/{id}` | 200 | 400, 404 |
| PATCH | `/api/listings/{id}` | 200 | 400, 404 |
| GET | `/api/listings/search?tag=drinkware` | 200 | 400 |
| GET | `/api/listings/by-owner/{ownerId}` | 200 | 400, 404 (owner) |

400 is invalid input, 404 a missing record or owner, 409 an email that another profile uses. A list or search without matches returns `[]`. Lists and searches are sorted by ID.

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
  -d '{"name": "Tea mug", "description": "Blue mug", "tags": ["drinkware", "mugs"]}'
```

## DTO decisions

Controllers accept and return only DTOs. The services map them to and from the entities.

| | Create | Replace (PUT) | Patch | Response |
|---|---|---|---|---|
| SellerProfile | `shopName`, `email`, `description`, optional `tags` | the same, all required | the same, all optional | the same and `id` |
| Product | `name`, `description`, `ownerId`, optional `tags` | `name`, `description`, `tags`, all required | the same, all optional | the same, `id` and `ownerId` |

- **PUT** takes the full editable state. A missing or null field is a 400, so a client cannot clear a field by accident.
- **PATCH** changes only the fields that are sent. **An explicit `null` counts as not sent**, so the field keeps its value. No field can be empty in the database except `tags`, and `"tags": []` removes all tags.
- **Tags** are replaced as a whole by PUT and PATCH. They keep their letter case. Search compares the complete tag and ignores case.
- **The owner of a listing never changes**, because a listing belongs to the seller who created it. PUT and PATCH have no `ownerId`.
- **IDs** are generated. An `id` in a request body is ignored, like any other unknown field.
- **Emails** are stored in lower case. The unique constraint then also rejects an email that differs only in case, even when two requests arrive at the same time.
- **Overlapping updates** of one record run one after the other (row lock), so two PATCH requests on different fields both keep their change.
- Spaces around names, descriptions and tags are removed. Limits: 255 characters for names and emails, 2000 for descriptions, 50 per tag. Text with a NUL character (`\u0000`) is a 400, because PostgreSQL cannot store it.

## Verification

`./mvnw test` runs 39 tests against PostgreSQL. All pass.

| Check | Result | Where |
|---|---|---|
| Create, list, get, replace, patch, search in both modules | Pass | `ApiIntegrationTests` |
| GET responses contain exactly the DTO fields | Pass | `readsReturnTheDtoFields` |
| PUT replaces every field, keeps ID and owner | Pass | `putReplacesEveryEditableFieldButNotIdOrOwner` |
| PATCH of one field keeps the rest, null is ignored | Pass | `patchChangesOnlySentFieldsAndTreatsNullAsOmitted` |
| Mixed-case search, whole tag only, no duplicates, no results | Pass | `searchMatchesWholeTagInAnyCaseAndReturnsEachRecordOnce` |
| Listings of an owner, of an owner without listings, of an unknown owner | Pass | `listingsAreFoundThroughTheirOwner` |
| Invalid input is a 400 | Pass | `invalidBodiesAreRejected`, `invalidParametersAreRejected`, `tooLongValuesAreRejected` |
| Lists stay in ID order after an update | Pass | `listsStayInIdOrderAfterAnUpdate` |
| Missing record or owner is a 404 | Pass | `missingRecordsAndOwnersAreNotFound` |
| Duplicate email is a 409 in any case | Pass | `emailOfAnotherProfileIsRejectedInAnyCase` |
| Concurrent creates with one email: one succeeds, the rest are a 409 | Pass | `ConcurrencyTests` |
| Concurrent patches of one record keep each other's changes | Pass | `ConcurrencyTests` |
| Records survive a restart | Pass | By hand: created the sample, restarted the app, read both records again |

### Postman

Import `postman/Independent-Makers-Marketplace.postman_collection.json` and run the folders in order against a running app. It has 28 requests: the sample walkthrough, both modules and the error cases. Every request checks its own status code, and most also check the body. It creates new emails on each run, so you can run it again.
