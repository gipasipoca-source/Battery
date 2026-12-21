package it.valori.batteria;

interface IBatteryService {
    void destroy() = 16777114; // codice richiesto da Shizuku
    String readBattery() = 1;
    String setChargeLimit(int percent) = 2;

    /** Andamento del livello e consumo per app (vedi UsageParser). */
    String readUsage() = 3;

    /** Ricerca (comandi fissi) di dove il telefono tiene la batteria degli orologi. */
    String findWatches() = 4;
}
