package it.valori.batteria;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Avvisi del Bluetooth (dispositivo collegato o scollegato, batteria cambiata): aggiornano il widget
 * anche quando l'app è chiusa e il servizio in tempo reale non gira.
 */
public class BluetoothReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Devices.enabled(context)) return;
        Devices.onEvent(context, intent);
        BatteryWidget.updateAll(context);
        // Dopo la connessione la batteria arriva con qualche secondo di ritardo: si ricontrolla.
        if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(intent.getAction())) {
            BatteryWidget.soon(context, 10_000, 1);
            BatteryWidget.soon(context, 45_000, 2);
        }
    }
}
