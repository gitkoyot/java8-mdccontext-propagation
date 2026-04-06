# MDC Context Propagation

## Project Overview

Demo project showing MDC (Mapped Diagnostic Context) propagation in reactive WebFlux applications.
The core problem: MDC is thread-local and gets lost when Reactor switches threads (e.g., `Schedulers.boundedElastic()`).
The solution: Reactor hooks (`Hooks.onEachOperator` + `Schedulers.onScheduleHook`) that automatically restore MDC from Reactor Context on every signal/thread hop, plus a Logback filter (`MdcRequiredFilter`) that suppresses logs without MDC context to make the difference immediately visible.

## Tech Stack

- **Java 8** (source/target compatibility) compiled with **JDK 17**
- **Spring Boot 2.6.15** with **WebFlux** (Netty)
- **Logback** (default SLF4J/Logback, NOT Log4j2)
- **Lombok** for boilerplate reduction
- **Gradle 8.12** with Gradle Wrapper

## Build & Run

```bash
# Build (requires JAVA_HOME pointing to JDK 17)
export JAVA_HOME="/c/Program Files/Microsoft/jdk-17.0.18.8-hotspot"
./gradlew clean build

# Run server (port 8080)
./gradlew :mdc-server:bootRun

# Run client (port 8081, requires server running)
./gradlew :mdc-client:bootRun

# Run without MDC propagation (to see logs disappear on boundedElastic)
./gradlew :mdc-server:bootRun --args='--spring.profiles.active=nopropagator'
```

## Module Structure

### mdc-propagator (shared library)
- `MdcKeys` - constants for MDC keys (requestId, traceId) and Reactor Context key
- `MdcContextLifter` - `CoreSubscriber` decorator that restores full MDC from Reactor Context on each signal
- `MdcContextPropagatorConfig` - `@Configuration` with `@PostConstruct` that installs Reactor hooks; disabled with `@Profile("!nopropagator")`
- `MdcRequiredFilter` - Logback `Filter<ILoggingEvent>` that suppresses log events without `requestId` in MDC

### mdc-server (WebFlux server, port 8080)
- `RequestIdWebFilter` - generates requestId per request, adds to MDC, captures full MDC snapshot via `MDC.getCopyOfContextMap()`, injects into Reactor Context via `.contextWrite()`
- `DemoController` - REST endpoint `/api/demo` that logs across thread boundaries
- `WorkService` - executes on `Schedulers.boundedElastic()` to demonstrate MDC propagation

### mdc-client (WebFlux client, port 8081)
- `WebClientConfig` - `WebClient` with filter that propagates MDC fields as HTTP headers
- `ServerCallerService` - calls server, captures full MDC snapshot, logs on `boundedElastic` threads
- `CommandLineRunner` in `ClientApplication` (disabled in test profile)

## Key Design Decisions

1. **Hooks-based propagation** - MDC propagation is initialized via `@PostConstruct` in a `@Configuration` class, NOT in business logic
2. **Profile-based toggle** - `@Profile("!nopropagator")` allows disabling hooks for testing; use `--spring.profiles.active=nopropagator`
3. **Full MDC snapshot** - `MDC.getCopyOfContextMap()` captures the entire MDC (all keys from any source), stored under a dedicated `MDC_CONTEXT_MAP` key in Reactor Context (avoids ClassCastException with non-String Reactor Context entries like SecurityContext)
4. **Two-layer hook approach**:
   - `Hooks.onEachOperator` with `Operators.lift` - restores MDC on every reactive signal
   - `Schedulers.onScheduleHook` - captures MDC at schedule time, restores at run time
5. **Logback MdcRequiredFilter** - suppresses logs without `requestId` in MDC; application loggers use a `TRACED` appender with this filter, making the impact of disabled propagation immediately visible (logs disappear entirely instead of showing empty fields)

## Logback Configuration

Two appenders are configured:
- `CONSOLE` - standard appender for framework/startup logs (no MDC filter)
- `TRACED` - application appender with `MdcRequiredFilter` (requires `requestId` in MDC)

Application loggers (`com.example.mdc.server.controller`, `.service`, `.filter`) use `TRACED` with `additivity="false"`.

## Testing

- `MdcPropagationWithHooksTest` - default profile, asserts requestId survives `boundedElastic` thread hop
- `MdcPropagationWithoutHooksTest` - `nopropagator` profile, asserts requestId is lost (null)
- `ClientMdcPropagationTest` - verifies MDC propagation via StepVerifier on `boundedElastic`
- Server tests use `forkEvery = 1` because Reactor hooks are JVM-global and would leak between test classes

## Logback Pattern

```
%d{HH:mm:ss.SSS} [%thread] [requestId=%X{requestId}] [traceId=%X{traceId}] %-5level %logger{36} - %msg%n
```
