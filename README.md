<p align="left">
  <img src="src/main/resources/static/images/sawaab-logo.svg" alt="Sawaab.in badge" width="72">
</p>

# Compare Tools

**Compare Tools** is an open source project that bundles small, reliable comparison utilities into one
website. Today it hosts one tool — **Excel Compare** — which compares two folders of Excel workbooks
sheet by sheet, row by row and cell by cell, and shows every difference instead of hiding it.

One Spring Boot application provides both the site (home, about, tools) and the tool itself, so there is
nothing else to install besides a JDK.

Created and maintained by **Mohd** — [sawaab.in](https://sawaab.in).

---

## What is inside

| Part | Description |
|---|---|
| **Website** | Homepage with the two main menus **About** and **Tools**, an about page and a tools overview |
| **Excel Compare** | The comparison tool: two folder paths in, a table of matching/mismatching workbooks out |
| **Details view** | Cell-level report per file pair (sheet, row, column, source value, target value) |
| **Saved configurations** | Source/target folder pairs persisted in an embedded H2 database and reusable |
| **Release package** | `release.sh` builds a thin jar distribution with start/stop scripts for Linux, macOS and Windows |

## Pages

| Page | Route | Content |
|---|---|---|
| Home | `/` | Hero, the menu cards **Tools** and **About**, and the featured Excel Compare tool |
| About | `/about` | Developer/creator details, why the project exists, how it is built, contributing |
| Tools | `/tools` | Every available tool — currently Excel Compare with an *Open Excel Compare* button |
| Excel Compare | `/excel-compare` | The comparison form, the result table and the saved configurations |
| Details | `/excel-compare/details/{index}` | Cell differences of one workbook pair |

The sticky site header (logo + **About** / **Tools** menu) is present on every page; the current menu entry
is highlighted.

## Features of Excel Compare

| Feature | Behaviour |
|---|---|
| Compare whole folders | Reads all `.xlsx`, `.xlsm` and `.xls` files of both folders (non-recursive) |
| Name matching ignoring numbers | `customer.xlsx` is paired with `customer_99293_0.xlsx` — both reduce to `customer` |
| Complete cell comparison | Every sheet, every row and every cell of a row is compared, not only the first mismatch |
| Row and cell counters | The result table shows *Row differences* (distinct rows) and *Cell differences* per file |
| Clear status | Green `MATCH` or red `MISMATCH` badge with a one-line reason below the badge |
| Details link | Every row links to the differing cells of that pair |
| Re-compare one file | *Compare file* re-reads only the selected pair after a workbook was fixed |
| Progress popup | Both buttons show a modal progress bar with the file that is currently compared and the percentage of completion |
| Shutdown button | Stops the application from the site menu after a confirmation dialog, via the actuator shutdown endpoint on `127.0.0.1:8081` (only from the machine that runs the application) |
| Saved configurations | Save, reuse (*Use*) and delete (*Delete*) folder pairs; duplicates are stored once |
| Robust errors | Missing folders, unreadable workbooks and structural differences are reported, never thrown at the user |

## Technology

| Area | Used |
|---|---|
| Runtime | Java 25 (`pom.xml` → `java.version=25`) |
| Framework | Spring Boot 4.2.1 — Spring Framework 7.1.1, Spring MVC, Thymeleaf 3.1.7 |
| Persistence | Spring Data JDBC, H2 2.5.252 (file mode), `schema.sql` |
| Excel | Apache POI 5.2.5 (`poi-ooxml`, pinned via `poi.version`) |
| Operations | Spring Boot Actuator — `/actuator/health` and a local-only `/actuator/shutdown` on management port 8081 |
| Helpers | Lombok 1.18.48 |
| Build | Maven wrapper (`mvnw` / `mvnw.cmd`) |
| Tests | JUnit 6, AssertJ, Mockito, `@WebMvcTest`, `@SpringBootTest` + MockMvc |

## Getting started

Requirements: **JDK 25** on `PATH` (or `JAVA_HOME`). No external database is needed — an embedded H2
database file is created on the first start.

```bash
# run from source
./mvnw spring-boot:run          # Linux / macOS
mvnw.cmd spring-boot:run        # Windows

# build and test
./mvnw clean package            # executable jar in target/
./mvnw test                     # whole test suite
```

Then open <http://localhost:8080>:

1. the **homepage** shows the two menu entries and the featured tool,
2. **Tools** lists Excel Compare — press *Open Excel Compare* (or go straight to `/excel-compare`),
3. enter a source and a target folder and press **Compare all files**.

## Using Excel Compare

1. **Compare all files** — enter the absolute source and target folder paths and submit the form.
   While the comparison runs, a progress popup shows the workbook that is currently read and the percentage
   of completion; when it is done the page scrolls down to the result table. The result table lists every pair:

   | # | Source file name | Target file name | Compare status | Row differences | Cell differences | Details |
   |---|---|---|---|---|---|---|
   | 1 | customer.xlsx | customer_99293_0.xlsx | **MATCH**<br>*Identical content* | 0 | 0 | Show details |
   | 2 | invoice.xlsx | invoice_2024_5.xlsx | **MISMATCH**<br>*2 cells differ* | 2 | 2 | Show details |

2. **Inspect a file** — *Show details* opens the cell-level page: status badge, summary, *Source file* /
   *Target file*, *Row differences* / *Cell differences*, the pairing note, structural notes and the table of
   differing cells (sheet, row, column, source value, target value).

3. **Re-compare one file** — after fixing a workbook press **Compare file** on the details page. Only that pair
   is read again (by the same name key) and the row is refreshed with `File re-compared: <file>`. The same
   progress popup reports the file name and the percentage.

4. **Save a folder pair** — **Save configuration** stores the two paths; the *Saved configurations* card lists
   source folder, target folder and save time with two actions:
   - **Use** — load the pair into the form fields,
   - **Delete** — remove the row from the database.

   Configurations are persisted in H2 and survive restarts; the last comparison result itself lives in the HTTP
   session.

5. **Errors** — empty fields, non-existing folders and unreadable workbooks are answered with a red alert on the
   page instead of a server error.

6. **Shutdown** — the **Shutdown** button in the site header opens a confirmation dialog (*Cancel* / *Stop application*),
   then posts to the actuator shutdown endpoint on `127.0.0.1:8081` and waits until the application stops answering.
   It only works while the page is open on the machine that runs the application; running comparisons are interrupted
   and the session result is lost.

## How the comparison works

### 1. Collecting the workbooks

Both folders are read **flat** (not recursive). Supported formats are `.xlsx`, `.xlsm` and `.xls`
(case-insensitive, the real format is detected by POI's `WorkbookFactory`). Excel lock files (`~$name.xlsx`)
and every other file type are ignored.

### 2. Pairing by name, ignoring numbers

A comparison key is derived from every file name:

1. drop the extension,
2. lowercase the name,
3. remove every digit run,
4. replace `_`, `-`, `.` and whitespace with `_`,
5. trim leading and trailing `_`.

| File name | Comparison key |
|---|---|
| `customer.xlsx` | `customer` |
| `customer_99293_0.xlsx` | `customer` |
| `Customer-2024_0001.xlsx` | `customer` |
| `2024.xlsx` | `2024` (fallback: lowercased name) |

Files sharing a key are paired **in alphabetical order**; files without a counterpart become `MISMATCH`
with *File is missing in the source/target folder*. When the two paired names differ, the details page
explains it: *“Files were paired by name ignoring numbers: 'customer.xlsx' with 'customer_99293_0.xlsx'”*.

### 3. Comparing a pair

- **Sheets** are compared by position, from the first up to the sheet count of the larger workbook. **Every sheet is
  compared completely** — a sheet that already contains hundreds of differences never stops the run, so later sheets
  are inspected as well. A sheet that exists in only one workbook, or a different sheet name at the same position, is
  a structural note.
- **Rows and cells:** for every row index `0 … max(lastRowNum)` both rows are compared cell by cell from
  `0 … max(lastCellNum)` — including cells that exist on one side only.
- **Values** are compared as Excel displays them: `DataFormatter` (locale `US`) plus a `FormulaEvaluator`;
  a formula that cannot be evaluated falls back to its raw representation. Values are trimmed, blank cells
  count as an empty string.
- **Counters:** every differing cell is a `CellDifference` (sheet, 1-based row, column letter, source value,
  target value). *Row differences* counts the distinct rows with at least one difference, *Cell differences*
  counts the differing cells.
- **Status:** `MATCH` requires no cell difference **and** no structural note; everything else is `MISMATCH`.
  A workbook that cannot be read is reported as `MISMATCH` with *File could not be read: …*.
- **Limit:** the details list stores at most **250 differences per sheet** (a completely different workbook would
  otherwise create an endless page); every sheet is still compared and counted, so the *Row differences* and
  *Cell differences* columns are exact totals over all sheets. The details page flags the truncated list.

### 4. Re-comparing a single file

**Compare file** re-derives the key from the stored names, looks the workbook up again in both folders (exact
name first, otherwise the first file of that key group — so renamed or newly added files are picked up) and
compares just that pair. The refreshed result replaces only that row of the session result.

## HTTP endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/` | homepage: hero, menu cards, featured tool |
| `GET` | `/about` | creator details and information about the open source project |
| `GET` | `/tools` | tools overview with the Excel Compare entry |
| `GET` | `/excel-compare` | comparison form, saved configurations, last result of the session |
| `POST` | `/excel-compare/compare` | compares both folders and stores the result in the session |
| `POST` | `/excel-compare/compare/async` | starts the comparison as a background job, returns `{"jobId": "…"}` |
| `GET` | `/excel-compare/progress/{jobId}` | progress JSON (`currentFileName`, `completedFiles`, `totalFiles`, `percentage`, `finished`, `errorMessage`, `redirectUrl`) |
| `POST` | `/excel-compare/configurations` | saves the entered source/target pair |
| `GET` | `/excel-compare/configurations/{id}` | loads a saved pair into the form |
| `POST` | `/excel-compare/configurations/{id}/delete` | deletes a saved pair |
| `GET` | `/excel-compare/details/{fileIndex}` | cell differences of one file pair |
| `POST` | `/excel-compare/details/{fileIndex}/compare` | re-compares that single file pair |
| `POST` | `/excel-compare/details/{fileIndex}/compare/async` | re-compares that pair as a background job, returns `{"jobId": "…"}` |
| `GET` | `/css/compare.css`, `/js/compare-progress.js`, `/js/app-shutdown.js`, `/images/*.svg` | static resources |
| `GET` | `/h2-console` | H2 web console (development aid) |
| `GET` | `http://127.0.0.1:8081/actuator/health` | actuator health check (management server, loopback only) |
| `POST` | `http://127.0.0.1:8081/actuator/shutdown` | stops the application (management server, loopback only, POST only) |

All forms use POST/Redirect/GET; results and errors are shown through flash attributes. The asynchronous endpoints
are used by the progress popup (`static/js/compare-progress.js`): the form is posted with `fetch`, the returned job id
is polled until the comparison finished, and the finished job stores its result in the HTTP session before the page
navigates to the `redirectUrl`. When JavaScript is not available the forms fall back to the synchronous endpoints.
The shutdown button (`static/js/app-shutdown.js`) posts to the actuator endpoint on the separate management server and
polls the application until it no longer answers, so the user sees a clear *Application stopped* confirmation.

## Project structure

```
comparetool/
├── pom.xml, mvnw, mvnw.cmd              Maven build (Java 25, Spring Boot 4.2.1)
├── release.sh                           release package builder (thin jar)
├── src/main/java/com/mohd/comparetool/
│   ├── ComparetoolApplication.java      entry point, creates ./data before start-up
│   ├── controller/
│   │   ├── HomeController.java          /, /about, /tools
│   │   ├── ExcelCompareController.java  compare (sync + async), progress, configurations, details
│   │   └── ShutdownLinkAdvice.java      exposes the local actuator shutdown URL to every page
│   ├── model/
│   │   ├── CellDifference.java          one differing cell
│   │   ├── CompareConfiguration.java    saved source/target pair (@Table)
│   │   ├── CompareProgress.java         progress JSON of a running comparison
│   │   ├── CompareStatus.java           MATCH / MISMATCH
│   │   ├── FileComparisonResult.java    per-file result: counts, notes, pairing note
│   │   └── FolderComparisonResult.java  result of a whole folder run (session object)
│   ├── repository/
│   │   └── CompareConfigurationRepository.java
│   └── service/
│       ├── CompareException.java        invalid folder / unreadable input
│       ├── CompareJob.java              state of a background comparison
│       ├── CompareJobService.java       startFolderComparison, startFileComparison, findJob, discardJob
│       ├── CompareProgressListener.java current file callback of a comparison
│       ├── CompareService.java          compareFolders(...), compareFile(...), listener overloads
│       ├── ConfigurationService.java    findAll, findById, save, delete
│       └── impl/
│           ├── CompareJobServiceImpl.java     background jobs on virtual threads
│           ├── CompareServiceImpl.java        POI comparison, pairing, re-compare
│           └── ConfigurationServiceImpl.java  persistence of folder pairs
├── src/main/resources/
│   ├── application.yaml                 datasource, SQL init, H2 console, local-only actuator shutdown
│   ├── schema.sql                       compare_configuration table
│   ├── static/css/compare.css           styling of all pages (incl. progress popup and menu)
│   ├── static/js/compare-progress.js    async submit + polling of the progress popup
│   ├── static/js/app-shutdown.js        confirm + poll of the shutdown button
│   ├── static/images/sawaab-logo.svg    site logo (header, favicon, homepage, about)
│   ├── static/images/logo.svg           Excel Compare tool icon
│   └── templates/
│       ├── home.html                    homepage with the About / Tools menu
│       ├── about.html                   creator details and project background
│       ├── tools.html                   tools overview
│       ├── excel-compare.html           comparison page
│       ├── excel-compare-details.html   cell differences of one pair
│       └── fragments/
│           ├── layout.html              shared <head> and site header
│           └── progress-dialog.html     modal progress popup of both compare buttons
└── src/test/
    ├── java/com/mohd/comparetool/…      service, controller, render and context tests
    └── resources/application.yaml       in-memory H2 for tests
```

## Configuration

`src/main/resources/application.yaml`:

```yaml
spring:
  application:
    name: comparetool
  datasource:
    url: jdbc:h2:file:./data/appdb
    driver-class-name: org.h2.Driver
    username: sa
    password: ""
  sql:
    init:
      mode: always
  h2:
    console:
      enabled: true
      path: /h2-console
management:
  # The shutdown endpoint runs on its own server that is bound to loopback, so it cannot be reached from the network.
  server:
    port: 8081
    address: 127.0.0.1
  endpoints:
    web:
      exposure:
        include: health,shutdown
  endpoint:
    shutdown:
      access: unrestricted
```

| Setting | Meaning |
|---|---|
| `spring.datasource.url` | H2 file database; relative to the working directory (`data/` is created by the application) |
| `spring.sql.init.mode=always` | `schema.sql` runs on every start; the DDL is idempotent (`IF NOT EXISTS`) |
| `spring.h2.console` | Console at `/h2-console` — JDBC URL `jdbc:h2:file:./data/appdb`, user `sa`, empty password (development aid) |
| `management.server.port` / `management.server.address` | Separates the actuator endpoints onto `127.0.0.1:8081`, so `/actuator/shutdown` is not reachable over the network |
| `management.endpoints.web.exposure.include` | Exposes only `health` and `shutdown` (the default exposure is `health` alone) |
| `management.endpoint.shutdown.access` | The shutdown endpoint is disabled by default (`Access.NONE`); `unrestricted` enables it |

Frequent overrides:

```bash
java -jar target/comparetool-0.0.1-SNAPSHOT.jar --server.port=9090
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=9090
```

## Database

Only one table exists; it is created by `src/main/resources/schema.sql`:

```sql
CREATE TABLE IF NOT EXISTS "compare_configuration" (
	"id" BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
	"source_folder" VARCHAR(500) NOT NULL,
	"target_folder" VARCHAR(500) NOT NULL,
	"saved_at" TIMESTAMP NOT NULL,
	CONSTRAINT "uk_compare_configuration_folders" UNIQUE ("source_folder", "target_folder")
);
```

- The identifiers are **quoted and lowercase** because Spring Data JDBC quotes table and column names. Without
  quoting H2 stores them in upper case and the first repository query fails with *Table
  "compare_configuration" not found*.
- `CompareConfiguration` maps `id`, `source_folder`, `target_folder`, `saved_at` with `@Table` / `@Column`;
  `CompareConfigurationRepository` is a `ListCrudRepository` with
  `findBySourceFolderAndTargetFolder(...)` and `findAllByOrderBySavedAtDesc()`.
- The unique constraint backs the duplicate check in `ConfigurationServiceImpl.save(...)`: saving the same pair
  twice returns the existing row.
- To start empty, stop the application and delete `data/appdb.mv.db` (or delete rows in the H2 console).

## Release package

`release.sh` builds a **thin jar** (`java -Djarmode=tools -jar … extract`) and writes a ready-to-run layout:

```bash
./release.sh                 # build and package
./release.sh --skip-build    # reuse the jar in target/
./release.sh -o dist         # other output folder
./release.sh -v 1.0.0        # version written to release_notes.txt
./release.sh --help
```

Steps performed by the script:

1. check the JDK (`java` and `jar`, from `JAVA_HOME` or `PATH`),
2. read the version from `pom.xml`,
3. run `./mvnw -B -DskipTests package`,
4. extract the thin jar into `release/comparetool`,
5. rename `lib` to `libs` and rewrite the jar's `Class-Path` manifest header (folded to the 72-byte manifest
   limit, applied with `jar --update --manifest`) so `java -jar comparetool.jar` still finds its dependencies,
6. write `bin/`, `config/` and `release_notes.txt`.

Generated layout:

```
release/
├── bin/
│   ├── start.sh   shutdown.sh      Linux / macOS (PID file)
│   └── start.bat  shutdown.bat     Windows (detached process, lookup by command line)
├── comparetool/
│   ├── comparetool.jar             thin application jar
│   └── libs/                       third party dependencies
├── config/
│   └── application.yaml            external Spring Boot configuration
└── release_notes.txt               version, build date, usage
```

Behaviour of the generated scripts:

- they change into the release root, so `config/application.yaml`, `data/` and `logs/` resolve there,
- `JAVA_OPTS` (JVM options) and `APP_OPTS` (application arguments) are supported, own arguments are forwarded,
- logs: `logs/comparetool.log` (rolling, configured in the config) and `logs/comparetool-console.log` (process
  output),
- saved configurations are stored in `data/appdb.mv.db`,
- re-running `release.sh` replaces only `comparetool/`; existing `data/` and `logs/` are kept,
- `release/` is listed in `.gitignore`.

## Windows EXE with a bundled runtime (jpackage)

`generate-exe.sh` builds a self-contained Windows desktop application with `jpackage`: the app image
contains `CompareTool.exe`, the application jar and a bundled Java runtime, so the target machine needs
no JDK. Double-clicking the executable starts Spring Boot and opens `http://localhost:8080` in the
default browser.

```bash
./generate-exe.sh                  # mvn clean package + jpackage app image in dist/
./generate-exe.sh --skip-build     # reuse the jar in target/
./generate-exe.sh --console        # keep a console window with the server log
./generate-exe.sh --type exe       # installer instead of an app image (needs the WiX Toolset)
./generate-exe.sh --run            # start the generated application after packaging
./generate-exe.sh --help
```

Requirements: Windows with Git Bash (or MSYS2/Cygwin), a JDK 25 in `JAVA_HOME` (or on `PATH`) that
contains `jpackage` and `jmods`; the WiX Toolset is only needed for `--type exe` and `--type msi`.

Steps performed by the script:

1. `./mvnw -B -DskipTests clean package`,
2. verify that `target/comparetool-<version>.jar` is a Spring Boot executable jar and detect the
   `JarLauncher` main class,
3. stage the jar in `target/jpackage-input` (so `target/*.exe` or log files never end up in the image),
4. run `jpackage --type app-image --name CompareTool --app-version <version> --input … --main-jar … --main-class …
   --dest dist --java-options -Dcomparetool.open-browser=true --java-options -Dspring.main.headless=false`,
5. report the generated launcher and its bundled runtime.

Generated layout:

```
dist/CompareTool/
├── CompareTool.exe          launcher (double-click)
├── app/                     application jar
├── runtime/                 bundled Java runtime (no JDK required)
└── CompareTool.ico
```

The browser is opened by `BrowserLauncher` (`config/BrowserLauncher.java`), a component that listens to
`ApplicationReadyEvent` and uses the actual web server port. It is only active with
`comparetool.open-browser=true`, which the jpackage launcher passes; running the jar, the thin-jar release
package or a GraalVM native image therefore never opens a browser window on a server.

Notes and limitations:

- the app image is about 210 MB because it contains a complete Java runtime,
- `--type exe` or `--type msi` create installers and require the WiX Toolset (`candle.exe`, `light.exe`),
- without `--console` the launcher is a GUI application, so the server log only appears if
  `logging.file.name` is configured or the application is started with `--console`,
- `dist/` is listed in `.gitignore`.

## Tests

```bash
./mvnw test
```

| Test class | Count | Focus |
|---|---|---|
| `CompareServiceImplTest` | 21 | pairing with ignored numbers, cell/row counts, missing files, sheet differences, 250-differences-per-sheet storage cap, comparison of every sheet, untouched workbooks, single-file re-compare, progress callbacks |
| `CompareJobServiceImplTest` | 5 | background jobs: folder/file result, job state, error handling, discard |
| `ConfigurationServiceImplTest` | 8 | persistence, trimming, duplicate handling, delete, validation |
| `ExcelCompareControllerTest` | 31 | home/about/tools views, redirects, flash messages, session handling, form endpoints, async start and progress endpoints (mocked services) |
| `ExcelComparePageRenderTest` | 13 | real Thymeleaf rendering: homepage, about, tools, result table, details page, save/delete configuration, re-compare, progress popup and script, shutdown button and script, async comparison |
| `ShutdownEndpointTest` | 2 | actuator health is exposed and `/actuator/shutdown` is exposed as POST-only (405 on GET, never invoked) |
| `ComparetoolApplicationTests` | 1 | application context |

**81 tests in total.** They run against `src/test/resources/application.yaml`
(`jdbc:h2:mem:comparetool-test`), so the developer database below `data/` is never touched.

## Creator and contributing

- **Creator & maintainer:** Mohd — [sawaab.in](https://sawaab.in)
- GitHub profile and e-mail address are intentionally not published yet; the *Developer* card on `/about`
  contains prepared, commented-out entries (`about.html`) that only need to be uncommented and filled in.
- Bug reports, ideas and pull requests are welcome. Please keep the existing conventions, add tests for new
  comparison rules and update this README when behaviour changes.

## Notes and limitations

- Folder paths are typed as text and must exist on the machine that runs the application (server-side paths).
- Only the direct content of a folder is compared — sub-folders are ignored.
- Workbooks are paired by name ignoring numbers; when several files share a key they are paired alphabetically
  and the pairing note in the details view tells which files were matched.
- Values are compared as Excel displays them, so a different cell format alone can already produce a difference.
- Workbooks are opened **read-only**; a comparison never modifies, re-saves or "repairs" the compared files.
- At most 250 differences per sheet are stored for the details page; every sheet is still compared completely and the
  row/cell counters are exact totals.
- The progress popup requires JavaScript; without it both buttons post to the synchronous endpoints and the page
  reloads once the comparison is finished.
- After updating the application restart it before checking the pages: Thymeleaf caches the parsed templates, so a
  running instance keeps serving the old page. The script and stylesheet URLs are versioned (`?v=…`) so a browser
  cannot keep an outdated copy.
- The last comparison result lives in the HTTP session (lost on restart); saved configurations are persisted in
  H2. Each browser session keeps its own result, so several users can work independently.
- The **Shutdown** button stops the whole process through `/actuator/shutdown`. The actuator runs on its own
  management server bound to `127.0.0.1:8081`, so the button only works from the machine that runs the application —
  open the UI via `localhost` or `127.0.0.1`. Running comparisons are interrupted and the session result is discarded.
- Port `8081` must be free; if it is already taken the application cannot start. Change `management.server.port`
  (and restart) if you need another port — the menu button follows the configured port automatically.
- Anyone who is logged in on the application machine can stop the process; remote machines cannot reach the
  management endpoint. Do not expose a management port through a reverse proxy.
