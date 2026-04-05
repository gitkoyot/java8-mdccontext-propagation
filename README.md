# MDC Context Propagation in Spring WebFlux

## Problem

Reactive applications (WebFlux/Reactor) lose diagnostic context (MDC) in logs.

MDC relies on `ThreadLocal`, and Reactor switches threads on every `publishOn`/`subscribeOn`. When `WorkService` executes on `Schedulers.boundedElastic()`, MDC is empty - `requestId` and `traceId` disappear from logs:

```
14:30:01.123 [parallel-1]       [requestId=abc123] INFO  filter   - Incoming request: GET /api/demo
14:30:01.130 [parallel-1]       [requestId=abc123] INFO  controller - Handling request
14:30:01.250 [boundedElastic-1] [requestId=]       INFO  service  - Executing work    <-- requestId MISSING!
```

## Solution

This project demonstrates MDC propagation via **Reactor Hooks** - a mechanism that automatically restores MDC on every thread switch, without polluting business logic.

With the propagator enabled:

```
14:30:01.123 [parallel-1]       [requestId=abc123] INFO  filter   - Incoming request: GET /api/demo
14:30:01.130 [parallel-1]       [requestId=abc123] INFO  controller - Handling request
14:30:01.250 [boundedElastic-1] [requestId=abc123] INFO  service  - Executing work    <-- requestId present!
```

## Project Structure

```
MDCContextPropagation/
├── mdc-propagator/    # Library - MDC propagator (Reactor Hooks)
├── mdc-server/        # WebFlux server (port 8080)
└── mdc-client/        # WebFlux client (port 8081)
```

## How the Context Propagator Works

The propagator consists of two hooks registered in `@PostConstruct` of the `MdcContextPropagatorConfig` class:

### Hook 1: `Hooks.onEachOperator` + `Operators.lift`

Wraps every subscriber with `MdcContextLifter` - a decorator that on every signal (`onNext`, `onError`, `onComplete`) reads the MDC map from Reactor Context and calls `MDC.setContextMap()`.

```
Reactor Context (immutable, flows upstream through the chain)
    └── key "MDC_CONTEXT_MAP" → Map<String, String> {requestId=abc, traceId=xyz}
                                        │
                    ┌───────────────────┘
                    ▼
MdcContextLifter.onNext(value):
    1. Read map from Reactor Context
    2. MDC.setContextMap(map)             ← restore MDC on the current thread
    3. delegate.onNext(value)             ← forward the signal downstream
```

### Hook 2: `Schedulers.onScheduleHook`

Intercepts every `Runnable` submitted to a Reactor scheduler. Captures an MDC snapshot at scheduling time and restores it at execution time on the target thread.

```
Thread A (parallel-1):              Thread B (boundedElastic-1):
  MDC = {requestId=abc}
  captured = MDC.copy()
  scheduler.schedule(runnable)
                                      MDC.setContextMap(captured)  ← restore
                                      runnable.run()
                                      MDC.clear()                  ← cleanup
```

### End-to-End Data Flow

```
1. Request → RequestIdWebFilter
   ├── Generates requestId (UUID)
   ├── MDC.put("requestId", id)           ← sets MDC on the Netty thread
   └── .contextWrite(ctx → ctx.put(       ← injects into Reactor Context
         "MDC_CONTEXT_MAP", mdcMap))

2. DemoController.demo()
   └── workService.doWork()
       └── Mono.fromCallable(...)
           .subscribeOn(boundedElastic)    ← thread switch!
           │
           ├── [WITHOUT propagator] MDC is empty → logs without requestId
           │
           └── [WITH propagator]
               MdcContextLifter.onNext():
               ├── context.get("MDC_CONTEXT_MAP") → {requestId=abc}
               ├── MDC.setContextMap(map)
               └── log.info("requestId={}", MDC.get("requestId"))  ← abc!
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

Logs will show `[requestId=abc123]` on all threads, including `boundedElastic`.

### Server (WITHOUT propagator)

```bash
./gradlew :mdc-server:bootRun --args='--spring.profiles.active=nopropagator'
```

The same logs will show `[requestId=]` on `boundedElastic` threads - MDC is lost.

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

## Enabling/Disabling the Propagator

The propagator is controlled via a Spring profile:

- **Enabled** (default) - `MdcContextPropagatorConfig` with `@Profile("!nopropagator")` registers hooks in `@PostConstruct`
- **Disabled** - `--spring.profiles.active=nopropagator` - the configuration class is not loaded, hooks are not registered

This keeps business logic clean - no controller or service contains any MDC propagation code.
