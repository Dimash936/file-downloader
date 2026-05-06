# file-downloader

A command-line tool that downloads a file from a URL by fetching multiple byte-range chunks in parallel and writing them directly to disk.

## How it works

1. Sends a `HEAD` request to get the file size from `Content-Length`
2. Splits the file into chunks (default 2 MB each)
3. Downloads all chunks concurrently using a thread pool
4. Writes each chunk to its correct offset in the output file

## Build

```
./gradlew build
```

## Run

```
./gradlew run --args="<url> <output-path>"
```

Example — download a file served locally via Docker:

```bash
docker run --rm -p 8080:80 -v $(pwd):/usr/local/apache2/htdocs/ httpd:latest
./gradlew run --args="http://localhost:8080/myfile.zip myfile.zip"
```

## Test

```
./gradlew test
```
