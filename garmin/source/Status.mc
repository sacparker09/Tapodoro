import Toybox.Application;
import Toybox.Lang;
import Toybox.Time;

// The last status the phone sent, kept in storage so the glance can show it
(:background :glance)
module Status {
    const STORAGE_KEY = "status";

    function save(data as Object?) as Void {
        if (data instanceof Dictionary) {
            Application.Storage.setValue(STORAGE_KEY,
                data as Dictionary<Application.Storage.KeyType, Application.Storage.ValueType>);
        }
    }

    function load() as Dictionary? {
        return Application.Storage.getValue(STORAGE_KEY) as Dictionary?;
    }

    function kind(status as Dictionary?) as String {
        if (status == null || status[Protocol.KIND] == null) {
            return "none";
        }
        return status[Protocol.KIND] as String;
    }

    function title(status as Dictionary?) as String {
        if (status == null || status[Protocol.TITLE] == null) {
            return "";
        }
        return status[Protocol.TITLE] as String;
    }

    // Seconds until the round or break ends, negative once an ended break waits for the next
    // round; null when it has no end
    function secondsLeft(status as Dictionary?) as Number? {
        if (status == null) {
            return null;
        }
        var until = status[Protocol.UNTIL];
        if (until == null || until == 0) {
            return null;
        }
        var left = (until as Number) - Time.now().value();
        // Only a break runs on below zero; a round that's ending just shows 0:00
        if (left < 0 && !kind(status).equals("break")) {
            return 0;
        }
        return left;
    }

    function canResume(status as Dictionary?) as Boolean {
        if (status == null) {
            return false;
        }
        var resume = status[Protocol.CAN_RESUME];
        if (resume instanceof Boolean) {
            return resume;
        }
        return false;
    }

    function canStartNext(status as Dictionary?) as Boolean {
        if (status == null) {
            return false;
        }
        var next = status[Protocol.CAN_START_NEXT];
        if (next instanceof Boolean) {
            return next;
        }
        return false;
    }

    function blocked(status as Dictionary?) as Number {
        if (status == null || status[Protocol.BLOCKED] == null) {
            return 0;
        }
        return status[Protocol.BLOCKED] as Number;
    }

    // "12:05" or "1:02:05", or "-0:12" past the end of a break
    function clock(seconds as Number) as String {
        if (seconds < 0) {
            return "-" + clock(-seconds);
        }
        var h = seconds / 3600;
        var m = (seconds % 3600) / 60;
        var s = seconds % 60;
        if (h > 0) {
            return Lang.format("$1$:$2$:$3$", [h, m.format("%02d"), s.format("%02d")]);
        }
        return Lang.format("$1$:$2$", [m, s.format("%02d")]);
    }
}
