# Movie Tracker

Back-end for tracking films and series. Users keep watchlists with their progress, write reviews, and get statistics and recommendations. Moderators handle reported reviews. Admins manage the users and the catalogue, and import titles with their critic scores from three public APIs.

Made with Java, Spring Boot 4 (Web MVC, Data JPA, Security, GraphQL) and PostgreSQL 18. It has a REST API with JWT login, one GraphQL endpoint, and a Postman collection with a request for every endpoint. There is no front-end.

## Run it

Needed on Linux, macOS or Windows:

- **Docker** with Compose (Docker Desktop has both). It must be running.
- **JDK 21 or 25** (for example from https://adoptium.net). Check it with `java -version`; see [Problems](#problems) if yours is newer.
- An internet connection the first time. Maven comes with the project.

On Windows use PowerShell and write `.\mvnw.cmd` where this page says `./mvnw`.

1. Get the project, with the address from the "Code" button of its GitHub page, or download it there as a ZIP and unpack it:

   ```
   git clone https://github.com/cbrt512/MovieTracker.git movie-tracker
   cd movie-tracker
   ```

   Run every later command in this folder, the one with `compose.yaml`.
2. Copy the sample settings:

   ```
   cp .env.example .env
   ```

3. Open `.env` in an editor and fill in three values, without spaces or quotes:
   - `DB_PASSWORD`: any password for the database. Use letters, digits, `-` and `_`, because Docker Compose gives `$` and `#` a meaning.
   - `ADMIN_PASSWORD`: the password of the first admin, 12 characters or more, also from letters, digits, `-` and `_`. You need it again for Postman.
   - `JWT_SECRET`: a long random text. This command prints one:

     ```
     docker run --rm postgres:18 openssl rand -base64 48
     ```

4. Optional, but needed to see the import from the public APIs work: add the [API keys](#api-keys-optional).
5. Start the database:

   ```
   docker compose up -d --wait
   ```

6. Start the application, and leave the terminal open:

   ```
   ./mvnw spring-boot:run
   ```

   It is ready when the log says `Started MovieTrackerApplication`. The tables and the admin are created at the first start. Warnings there such as `constraint ... does not exist, skipping` are normal: the database was empty. The first start of a newer version on your old data can show one too.
7. Open http://localhost:8080/api/genres: the answer is `[]`, because the catalogue is still empty. Now go to [Postman](#postman).

To stop, press Ctrl+C, then `docker compose down`. The data stays for the next time. `docker compose down -v` also deletes the data.

## Environment variables

They all go in `.env`, which Docker Compose and the application both read. Git ignores this file: never commit it.

| Variable | Needed | Sample value | Meaning |
|---|---|---|---|
| `DB_NAME` | no | `movietracker` | Name of the database |
| `DB_USER` | no | `movietracker` | Database user |
| `DB_PASSWORD` | **yes** | empty | Password of that user |
| `DB_PORT` | no | `5432` | Port of PostgreSQL on your computer |
| `JWT_SECRET` | **yes** | empty | Key that signs the login tokens, at least 32 bytes |
| `ADMIN_EMAIL` | for the admin | `admin@example.com` | Email of the first admin |
| `ADMIN_PASSWORD` | for the admin | empty | Password of the first admin, at least 12 characters. If it is empty, the application starts without an admin |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:3000` | Front-end addresses that browsers may call from, separated by commas |
| `TMDB_ACCESS_TOKEN` | no | empty | TMDB read access token |
| `TMDB_API_KEY` | no | empty | TMDB API key, used if there is no access token |
| `OMDB_API_KEY` | no | empty | OMDb key, for the critic scores |

The `DB_` names and password count only at the first start, when the database is created, and the `ADMIN_` values only while there is no admin. To change them later, delete the data with `docker compose down -v` and start again.

## API keys (optional)

**Without any key** everything works except searching, importing and refreshing titles from TMDB, which answer 503. Admins can still create titles by hand, and the Postman collection passes. **To see the third-party part live, the keys are needed**: TMDB for searching and importing (TVmaze is called only after TMDB), OMDb for the critic scores.

1. **TMDB** (free): make an account on https://www.themoviedb.org, then open Settings, API and ask for a key. Put the "API Read Access Token" in `TMDB_ACCESS_TOKEN`, or the shorter "API Key" in `TMDB_API_KEY`. One is enough.
2. **OMDb** (free): ask for a key on https://www.omdbapi.com/apikey.aspx and open the activation link in the email. Put the key in `OMDB_API_KEY`. Without it, titles are imported without critic scores, and the answer has a warning.
3. **TVmaze** needs no key.

Restart the application after a change in `.env`.

## Features

| Who | Can do |
|---|---|
| Guest | Browse and search titles, genres, the top rated list and published reviews; register and log in |
| User | Also: own profile, password and image; watchlists; reviews and reports; statistics, recommendations, upcoming episodes; GraphQL |
| Moderator | Also: see reported and hidden reviews, hide or restore them, close reports |
| Admin | Also: manage users and roles, titles and genres, import titles, delete any review |

New accounts are users. An admin makes someone a moderator with `PATCH /api/users/{id}/role`.

Log in with `POST /api/auth/login` and send the token in the header `Authorization: Bearer <token>`. It is valid for one hour. Lists come in pages: `page` starts at 0, `size` is at most 50, and `sort` is for example `title,asc`. All errors of the REST endpoints have the same JSON form, with the status, a message and the path. The exceptions:

- GraphQL answers 200 with a list `errors`. A call to `/graphql` with the wrong method or content type gets 405 or 415 without a body.
- A request from a front-end address that is not in `CORS_ALLOWED_ORIGINS` gets 403 with a short text.
- An address that Tomcat itself cannot read, for example `/api/media/%zz`, gets its HTML page with 400.

### Account

A new email, a new password and the deletion of the account need the current password in the body (`currentPassword`). A user without an own profile image has a default one, so the address in `imageUrl` always works. An image is a JPEG or PNG of at most 2 MB and 4096 x 4096 pixels.

### Import

An admin searches TMDB (`GET /api/external-titles`) and imports a title by its id (`POST /api/media/imports`). The application takes the title from TMDB, the critic scores from OMDb, and the network and next episode of a series from TVmaze. If OMDb or TVmaze fails, the title is saved anyway and the answer has a warning. `PUT /api/media/{id}/external-data` refreshes it. If an admin renames an imported genre, later imports still find it, because its TMDB name is saved too.

### Watchlists

Every user has private and public lists. A public list is shared by link: the owner passes on the address with its id (`/api/watchlists/{id}`), and every logged-in user can then read it. There is no search for public lists.

### Reviews

Every user can write one review for a title, with a rating from 1 to 10. Everybody can read the published ones. Users report bad reviews; moderators hide them or leave them published, which closes the reports. A moderator cannot decide about an own review: another moderator or an admin must do it. The author still sees a hidden review and the note of the moderator, but cannot delete it.

### Insights

- **Top rated** (`/api/media/top-rated`): the score goes from 0 to 100. Reviews count 60% and critics 40%; if only one of the two exists, it counts alone.
- **Statistics** (`/api/users/me/stats`): titles by status, minutes of completed movies, average rating and favourite genres.
- **Recommendations** (`/api/users/me/recommendations`): titles with the genres that the user rated 7 or more, without those that are already in the user's lists or reviews.
- **Upcoming episodes** (`/api/users/me/upcoming-episodes`): the next episodes of the series in the user's lists.

### GraphQL

`POST /graphql` (with a token) gives a title, its newest reviews and the user's lists in one call, and only the fields the client asks for. It can also add a review. The schema is `src/main/resources/graphql/schema.graphqls`. A query can cost at most 200 points: each `mediaList` costs 40 and every other field 1, so one query can have at most four lists. REST stays the main API.

## How it is built

A request goes through these layers: the security filter checks the token, a **controller** receives the request and validates the body, a **service** holds the rules, and a **repository** talks to PostgreSQL. The answers are DTOs, never entities.

| Package | Content |
|---|---|
| `controllers`, `dto` | REST and GraphQL endpoints, and the form of requests and answers |
| `services` | Business rules and transactions |
| `repositories`, `entities` | Queries (method names, JPQL, native SQL) and the data model |
| `integrations` | Clients for TMDB, OMDb and TVmaze |
| `security`, `config` | JWT, password hashing, access rules, CORS |
| `exceptions` | Our own exceptions, and the handlers that turn errors into clear answers |

The database has 13 tables:

- **Users**: `users`, `user_profile_images`
- **Catalogue**: `media`, `movies`, `series`, `seasons`, `genres`, `media_genres`, `external_ratings`
- **Watchlists**: `watchlists`, `watchlist_items`
- **Reviews**: `reviews`, `review_reports`

`Movie` and `Series` inherit from `Media`, with one table for each class (`JOINED`): lists and reviews work with any title, while only a movie has a duration and only a series has seasons.

## Postman

The collection has a request for every endpoint, with a description, sample values and a test of the answer. The application must be running.

1. In the Postman desktop app choose Import and pick `postman/movie-tracker.postman_collection.json`.
2. Open the collection, then its variables. Put the `ADMIN_PASSWORD` from your `.env` in `adminPassword` and save. If you changed `ADMIN_EMAIL`, change `adminEmail` too. Do not export or share the collection with the password in it.
3. Set the folder `postman/` of this project as working directory (gear icon, App settings, Working directory), so that the app finds the sample files. Or pick the file again in each image request.
4. Run the whole collection, or the requests one by one from top to bottom: folder 01 logs in and saves the tokens, and later folders use the ids that earlier ones saved. Folder 12 deletes the sample titles, so the collection can run again.

Folder 05 (import) shows the third-party APIs live only with the [API keys](#api-keys-optional). Without them it accepts 503, so a green run does not show the import. Its saved examples show real answers.

Sample files in `postman/`:

| File | Used in | Expected answer |
|---|---|---|
| `avatar.png` | 02, Upload my image | 200 |
| `avatar.jpg` | 02, Replace my image | 200 |
| `too-big.png` (3 MB, the limit is 2 MB) | 11, 413 image too big | 413 |
| `not-an-image.txt` | 11, 415 not an image | 415 |

### From the terminal

With Docker only (put your password in place of the dots):

```
docker run --rm --add-host=host.docker.internal:host-gateway -v "${PWD}/postman:/etc/newman" postman/newman run movie-tracker.postman_collection.json --env-var "baseUrl=http://host.docker.internal:8080" --env-var "adminPassword=..."
```

Or with Node.js:

```
npx newman run postman/movie-tracker.postman_collection.json --working-dir postman --env-var "adminPassword=..."
```

## Tests

```
./mvnw test
```

Docker must be running: the tests start their own PostgreSQL and remove it at the end. They do not read your values from `.env`, do not touch your data and call no real API.

## Problems

- **Your JDK is newer than 26.** Install JDK 25 and point `JAVA_HOME` to it in the same terminal: `export JAVA_HOME=/path/to/jdk-25` on Linux and macOS, `$env:JAVA_HOME="C:\path\to\jdk-25"` in PowerShell.
- **Port 5432 is in use.** Set another `DB_PORT` in `.env`, for example `5433`, and start the database again.
- **Port 8080 is in use.** Start with `./mvnw spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"` and change `baseUrl` in Postman.
- **`password authentication failed`.** `DB_PASSWORD` changed after the first start. Put the old one back, or delete the data with `docker compose down -v`.
- **The admin cannot log in.** The admin was created with an earlier `ADMIN_PASSWORD`; the solution is the same.

## Credits

- This product uses the TMDB API but is not endorsed or certified by [TMDB](https://www.themoviedb.org).
- Critic scores: [OMDb API](https://www.omdbapi.com).
- Network and next episode of series: [TVmaze](https://www.tvmaze.com), licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
