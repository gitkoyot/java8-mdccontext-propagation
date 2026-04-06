# MDC Context Propagation in Spring WebFlux

## Problem

Reactive applications (WebFlux/Reactor) lose diagnostic context (MDC) in logs.

MDC relies on `ThreadLocal`, and Reactor switches threads on every `publishOn`/`subscribeOn`. When `WorkService` executes on `Schedulers.boundedElastic()`, MDC is empty - `requestId` and `traceId` disappear from logs, and with proper Logback filtering those log lines are suppressed entirely:

```
14:30:01.123 [reactor-http-nio-2] [requestId=abc123] INFO  filter     - Incoming request: GET /api/demo
14:30:01.130 [reactor-http-nio-2] [requestId=abc123] INFO  controller - Handling request
                                                                         ← WorkService: SILENCE, 0 log lines
```

## Solution

This project demonstrates MDC propagation via **Reactor Hooks** - a mechanism that automatically restores MDC on every thread switch, without polluting business logic.

With the propagator enabled, all log lines are visible with full context:

```
14:30:01.123 [reactor-http-nio-2] [requestId=abc123] INFO  filter      - Incoming request: GET /api/demo
14:30:01.130 [reactor-http-nio-2] [requestId=abc123] INFO  controller  - Handling request
14:30:01.250 [boundedElastic-1]   [requestId=abc123] INFO  WorkService - Executing on boundedElastic
14:30:01.350 [boundedElastic-1]   [requestId=abc123] INFO  WorkService - requestId from MDC = abc123
14:30:01.350 [boundedElastic-1]   [requestId=abc123] INFO  controller  - Mapping result
```

## Project Structure

```
MDCContextPropagation/
├── mdc-propagator/    # Library - MDC propagator (Reactor Hooks + Logback filter)
├── mdc-server/        # WebFlux server (port 8080)
└── mdc-client/        # WebFlux client (port 8081)
```

## How the Context Propagator Works

The propagator consists of two Reactor hooks registered in `@PostConstruct` of `MdcContextPropagatorConfig`, plus a Logback filter that suppresses logs without MDC context.

### Hook 1: `Hooks.onEachOperator` + `Operators.lift`

Wraps every subscriber with `MdcContextLifter` - a decorator that on every signal (`onNext`, `onError`, `onComplete`) reads the full MDC snapshot from Reactor Context and calls `MDC.setContextMap()`.

```
Reactor Context (immutable, flows upstream through the chain)
    └── key "MDC_CONTEXT_MAP" → Map<String, String> (full MDC snapshot)
                                        │
                    ┌───────────────────┘
                    ▼
MdcContextLifter.onNext(value):
    1. Read full MDC map from Reactor Context
    2. MDC.setContextMap(map)             ← restore entire MDC on the current thread
    3. delegate.onNext(value)             ← forward the signal downstream
```

### Hook 2: `Schedulers.onScheduleHook`

Intercepts every `Runnable` submitted to a Reactor scheduler. Captures a full MDC snapshot at scheduling time and restores it at execution time on the target thread.

```
Thread A (reactor-http-nio-2):          Thread B (boundedElastic-1):
  MDC = {requestId=abc, traceId=xyz}
  captured = MDC.getCopyOfContextMap()
  scheduler.schedule(runnable)
                                          MDC.setContextMap(captured)  ← restore
                                          runnable.run()
                                          MDC.clear()                  ← cleanup
```

### Logback Filter: `MdcRequiredFilter`

A Logback `Filter<ILoggingEvent>` that suppresses log events without `requestId` in MDC. Application loggers (controller, service, filter) use a `TRACED` appender with this filter, so:

- **With propagator**: MDC has `requestId` on all threads → filter passes → all logs visible
- **Without propagator**: MDC empty on `boundedElastic` → filter denies → logs completely suppressed

This makes the difference between enabled/disabled propagation immediately obvious.

### Full MDC Snapshot Propagation

The propagator copies the **entire MDC map**, not just specific keys. `RequestIdWebFilter` adds its values to MDC with `MDC.put()`, then captures a full snapshot via `MDC.getCopyOfContextMap()` and injects it into Reactor Context. Any values added to MDC by other filters or middleware are propagated as well.

### End-to-End Data Flow

```
1. Request → RequestIdWebFilter
   ├── MDC.put("requestId", id)              ← adds to existing MDC
   ├── MDC.put("traceId", traceId)           ← adds to existing MDC (if header present)
   ├── mdcSnapshot = MDC.getCopyOfContextMap()  ← captures FULL MDC
   └── .contextWrite(ctx → ctx.put(          ← injects full snapshot into Reactor Context
         "MDC_CONTEXT_MAP", mdcSnapshot))

2. DemoController.demo()
   └── workService.doWork()
       └── Mono.fromCallable(...)
           .subscribeOn(boundedElastic)       ← thread switch!
           │
           ├── [WITHOUT propagator]
           │   MDC is empty → MdcRequiredFilter denies → logs suppressed
           │
           └── [WITH propagator]
               MdcContextLifter.onNext():
               ├── context.get("MDC_CONTEXT_MAP") → {requestId=abc, traceId=xyz, ...}
               ├── MDC.setContextMap(fullMap)
               └── log.info(...)  ← MdcRequiredFilter passes → log visible
```

## Requirements

- **JDK 17** (compiles to Java 8 target)
- Gradle Wrapper (included)

## Building

```bash
./gradlew clean build
```

## Running

### Server (with propagator - default)

```bash
./gradlew :mdc-server:bootRun
```

Call the endpoint:
```bash
curl http://localhost:8080/api/demo
```

Logs will show all log lines with `[requestId=abc123]` on all threads, including `boundedElastic`.

### Server (WITHOUT propagator)

```bash
./gradlew :mdc-server:bootRun --args='--spring.profiles.active=nopropagator'
```

Log lines from `boundedElastic` threads are completely suppressed - only the initial filter and controller logs (on the Netty thread) are visible.

### Client (requires a running server)

```bash
./gradlew :mdc-client:bootRun
```

The client generates its own `requestId` and `traceId`, sends a request to the server, and logs the response on `boundedElastic`.

## Tests

```bash
# All tests
./gradlew test

# Server tests only
./gradlew :mdc-server:test
```

Tests automatically verify both scenarios:

| Test | Profile | Expected result |
|------|---------|-----------------|
| `MdcPropagationWithHooksTest` | default | `requestId` present in response |
| `MdcPropagationWithoutHooksTest` | `nopropagator` | `requestId` = null |
| `ClientMdcPropagationTest` | `test` | MDC propagated on `boundedElastic` |

Server tests use `forkEvery = 1` because Reactor hooks are JVM-global and would leak between test classes.

## Enabling/Disabling the Propagator

The propagator is controlled via a Spring profile:

- **Enabled** (default) - `MdcContextPropagatorConfig` with `@Profile("!nopropagator")` registers hooks in `@PostConstruct`
- **Disabled** - `--spring.profiles.active=nopropagator` - the configuration class is not loaded, hooks are not registered

This keeps business logic clean - no controller or service contains any MDC propagation code.
