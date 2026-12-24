package it.valori.batteria;

/** L'ultima Release letta da GitHub (Java puro). "size" è la dimensione dichiarata dell'APK allegato, 0 se non c'è. */
final class ReleaseInfo {
    final String version, target, page, published, notes;
    final long size;

    ReleaseInfo(String version, String target, String page, String published, String notes, long size) {
        this.version = version;
        this.target = target;
        this.page = page;
        this.published = published;
        this.notes = notes == null ? "" : notes;
        this.size = Math.max(0, size);
    }
}
