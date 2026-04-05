package com.example.mdc.propagator;

import java.util.Map;

import org.reactivestreams.Subscription;
import org.slf4j.MDC;
import reactor.core.CoreSubscriber;
import reactor.util.context.Context;

class MdcContextLifter<T> implements CoreSubscriber<T> {

    private final CoreSubscriber<T> delegate;

    MdcContextLifter(CoreSubscriber<T> delegate) {
        this.delegate = delegate;
    }

    @Override
    public void onSubscribe(Subscription s) {
        copyToMdc(delegate.currentContext());
        delegate.onSubscribe(s);
    }

    @Override
    public void onNext(T t) {
        copyToMdc(delegate.currentContext());
        delegate.onNext(t);
    }

    @Override
    public void onError(Throwable t) {
        copyToMdc(delegate.currentContext());
        delegate.onError(t);
    }

    @Override
    public void onComplete() {
        copyToMdc(delegate.currentContext());
        delegate.onComplete();
    }

    @Override
    public Context currentContext() {
        return delegate.currentContext();
    }

    @SuppressWarnings("unchecked")
    private void copyToMdc(Context context) {
        if (context.hasKey(MdcKeys.MDC_CONTEXT_MAP)) {
            Map<String, String> map = context.get(MdcKeys.MDC_CONTEXT_MAP);
            MDC.setContextMap(map);
        } else {
            MDC.clear();
        }
    }
}
