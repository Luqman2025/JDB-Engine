package com.luqman.inmemorydb.concurrency;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class QueryExecutor implements AutoCloseable {

    private final ExecutorService executorService;

    public QueryExecutor(int threadCount) {
        this.executorService = Executors.newFixedThreadPool(Math.max(2, threadCount));
    }

    public <T> Future<T> submit(Callable<T> task) {
        return executorService.submit(task);
    }

    public ExecutorService executorService() {
        return executorService;
    }

    @Override
    public void close() {
        executorService.shutdown();
    }
}
