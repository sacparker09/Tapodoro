import Toybox.Communications;
import Toybox.Lang;

// Messages to the Tapodoro phone app, through Garmin Connect
module Phone {
    // Asks the phone for the current status (sent when the app opens)
    function requestSync() as Void {
        send({ Protocol.ACTION => Protocol.ACTION_SYNC });
    }

    // Ends a pause early; the phone only does it while one is running
    function resume() as Void {
        send({ Protocol.ACTION => Protocol.ACTION_RESUME });
    }

    // Starts the next round early; the phone only does it while a break is waiting
    function startNext() as Void {
        send({ Protocol.ACTION => Protocol.ACTION_NEXT });
    }

    function send(message as Dictionary<Communications.TransmitKeyType, Communications.TransmitType>) as Void {
        Communications.transmit(message, null, new SendListener());
    }
}

class SendListener extends Communications.ConnectionListener {
    function initialize() {
        ConnectionListener.initialize();
    }

    // Phone out of range: the status will catch up when the app next opens
    function onComplete() as Void {}
    function onError() as Void {}
}
