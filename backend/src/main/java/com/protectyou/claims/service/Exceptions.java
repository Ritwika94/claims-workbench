package com.protectyou.claims.service;

/** Holder for service-level exceptions that the web layer maps to HTTP statuses. */
public final class Exceptions {
    private Exceptions() {}

    public static class NotFoundException extends RuntimeException {
        public NotFoundException(String message) { super(message); }
    }

    /** The caller acted on an out-of-date copy of the claim (optimistic concurrency). */
    public static class StaleVersionException extends RuntimeException {
        private final long currentVersion;

        public StaleVersionException(long currentVersion) {
            super("This claim was changed by someone else since you loaded it. Review the latest version and try again.");
            this.currentVersion = currentVersion;
        }

        public long getCurrentVersion() { return currentVersion; }
    }

    public static class ForbiddenException extends RuntimeException {
        private final String code;

        public ForbiddenException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() { return code; }
    }

    public static class BadRequestException extends RuntimeException {
        private final String code;

        public BadRequestException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() { return code; }
    }
}
