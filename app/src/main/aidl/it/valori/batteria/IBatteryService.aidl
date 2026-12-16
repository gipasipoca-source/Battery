package it.valori.batteria;

interface IBatteryService {
    void destroy() = 16777114; // codice richiesto da Shizuku
    String readBattery() = 1;
    String setChargeLimit(int percent) = 2;
}
