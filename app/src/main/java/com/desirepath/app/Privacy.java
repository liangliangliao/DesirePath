package com.desirepath.app;

final class Privacy {
    static final String ALLOW_SCREENSHOTS="allowScreenshots";
    static boolean allowScreenshots(boolean saved){
        return saved;
    }
    static boolean blockScreenshots(boolean saved){
        return !allowScreenshots(saved);
    }
}
