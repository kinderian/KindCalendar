# KindCalendar

Another Calendar app with Scheduled Tasks feature.

## Windows compatibility

KindCalendar has been tested on Windows and is confirmed to work on Windows.
On Windows, use the Gradle Wrapper batch script:

```powershell
.\gradlew.bat run
```

## Run

### Run

```sh
./gradlew run
```

> You can't see bootstraping logs. For this run `./gradlew run debug`.

### Debug Mode

See all bootstraping logs for debugging and development.

```sh
./gradlew run debug
```

## Build for Distribution using GraalVM Native Compiler

### Compile

```sh
./gladlew clean nativeCompile
```

### Compile enabling All Logs

```sh
./gladlew clean nativeDebug
```