# KindCalendar

Another Calendar app with Scheduled Tasks feature.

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