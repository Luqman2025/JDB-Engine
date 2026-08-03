# Java In-Memory Database Engine

An in-memory relational database engine built with Core Java 21, Maven, JUnit 5, and SLF4J. It supports table management, CRUD operations, aggregates, hash indexing, concurrent query execution, parallel `SELECT`, and snapshot-based persistence.

## Requirements

- Java 21 or newer
- Windows PowerShell 5.1 or newer

The repository includes a local `mvnw.cmd` helper so Maven does not need to be installed globally on Windows.

## Project Structure

```text
src/main/java/com/luqman/inmemorydb/
  App.java
  benchmark/BenchmarkRunner.java
  cli/InteractiveShell.java
  concurrency/QueryExecutor.java
  engine/DatabaseEngine.java
  exception/DatabaseException.java
  index/HashIndex.java
  model/
  parser/SQLParser.java
  persistence/SnapshotManager.java
  query/Commands.java
  storage/

src/test/java/com/luqman/inmemorydb/
  engine/
  index/
  parser/
  persistence/
  storage/
```

## Features

- Create, drop, show, and describe tables
- Insert, select, update, and delete rows
- `WHERE`, `ORDER BY`, `LIMIT`, and `DISTINCT`
- Aggregate functions: `COUNT`, `SUM`, `AVG`, `MIN`, `MAX`
- Hash index support
- Concurrent query execution using `ExecutorService`, `Callable`, and `Future`
- Table protection with `ReentrantReadWriteLock`
- Parallel `SELECT` for larger tables
- Save and load database snapshots with Java serialization
- Interactive SQL shell
- Benchmark runner for insert, select, update, and delete performance

## Build

Run all tests:

```powershell
.\mvnw.cmd clean test
```

Build the application JAR:

```powershell
.\mvnw.cmd clean package
```

## Run the Shell

Start the interactive SQL shell:

```powershell
.\mvnw.cmd -q exec:java -Dexec.mainClass=com.luqman.inmemorydb.App
```

Example commands:

```sql
CREATE TABLE users(id INT PRIMARY KEY AUTO_INCREMENT, name STRING, score DOUBLE);
INSERT INTO users VALUES ('Alice', 91.5);
INSERT INTO users VALUES ('Bob', 88.0);
SELECT * FROM users;
UPDATE users SET name = 'Bobby' WHERE id = 2;
DELETE FROM users WHERE id = 1;
SHOW TABLES;
DESCRIBE users;
SAVE DATABASE;
LOAD DATABASE;
CREATE INDEX ON users(name);
```

Type `exit` or `quit` to close the shell.

## Run the Benchmark

Run the benchmark module:

```powershell
.\mvnw.cmd -q exec:java -Dexec.mainClass=com.luqman.inmemorydb.benchmark.BenchmarkRunner
```

The benchmark measures insert, select, update, and delete performance for datasets of 1,000, 10,000, 50,000, and 100,000 rows and prints approximate memory usage deltas.

## Supported SQL

### Table Management

```sql
CREATE TABLE users(id INT PRIMARY KEY AUTO_INCREMENT, name STRING, score DOUBLE);
DROP TABLE users;
SHOW TABLES;
DESCRIBE users;
```

### Data Manipulation

```sql
INSERT INTO users VALUES ('Alice', 91.5);
INSERT INTO users (name, score) VALUES ('Bob', 88.0);
SELECT * FROM users;
SELECT name, score FROM users WHERE id = 1 ORDER BY score DESC LIMIT 5;
UPDATE users SET name = 'Bobby' WHERE id = 2;
DELETE FROM users WHERE id = 1;
```

### Aggregates

```sql
SELECT COUNT(*) FROM users;
SELECT SUM(score) FROM users;
SELECT AVG(score) FROM users;
SELECT MIN(score) FROM users;
SELECT MAX(score) FROM users;
```

### Indexing and Persistence

```sql
CREATE INDEX ON users(name);
SAVE DATABASE;
LOAD DATABASE;
```

## Threading Model

- `ExecutorService`, `Callable`, and `Future` are used for concurrent query execution.
- `ReentrantReadWriteLock` protects table operations and catalog access.
- Large `SELECT` queries split filtering work into chunks and combine the results.

## Logging

The engine uses SLF4J and logs:

- executed query text
- execution time
- table creation
- inserts
- updates
- deletes
- errors

## Persistence

Snapshots are stored using Java serialization. By default, `SAVE DATABASE;` and `LOAD DATABASE;` use `database.snapshot` in the project root.

## Testing

The JUnit 5 test suite covers:

- parser behavior
- CRUD operations
- aggregates
- hash index behavior
- concurrent reads and writes
- read-write lock behavior
- parallel `SELECT` correctness
- persistence round-trips

Run the tests with:

```powershell
.\mvnw.cmd test
```
