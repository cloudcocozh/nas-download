package com.nastool.mobile;

/** Activity-owned admission and read-generation state, independent of replaceable views. */
final class NasRequestState {
    private boolean loginInFlight;
    private long searchGeneration;
    synchronized boolean beginLogin() {
        if (loginInFlight) return false;
        loginInFlight = true;
        return true;
    }
    synchronized boolean loginInFlight() { return loginInFlight; }
    synchronized void finishLogin() { loginInFlight = false; }
    synchronized long nextSearch() { return ++searchGeneration; }
    synchronized boolean acceptsSearch(long generation) { return generation == searchGeneration; }
}
