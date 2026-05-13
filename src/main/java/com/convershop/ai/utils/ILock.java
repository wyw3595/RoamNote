package com.convershop.ai.utils;

public interface ILock {

    boolean tryLock(Long timeoutSec);
    void unLock();
}
