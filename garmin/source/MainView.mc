import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Timer;
import Toybox.WatchUi;

// Brand colours from the phone app (ui/theme/Color.kt)
(:glance)
module Colors {
    const ACCENT = 0xFF7A4D;
    const MUTED = 0xB9C3D1;
}

// The full screen: what's running, a large countdown, and the round's blocked count.
// During a break, select (or a tap) starts the next round early.
class MainView extends WatchUi.View {

    private var _timer as Timer.Timer?;
    private var _starting as Boolean = false;

    function initialize() {
        View.initialize();
    }

    function onShow() as Void {
        _timer = new Timer.Timer();
        (_timer as Timer.Timer).start(method(:onTick), 1000, true);
    }

    function onHide() as Void {
        if (_timer != null) {
            (_timer as Timer.Timer).stop();
            _timer = null;
        }
    }

    function onTick() as Void {
        WatchUi.requestUpdate();
    }

    // Shows "Starting…" until the phone's next status arrives
    function markStarting() as Void {
        _starting = true;
        WatchUi.requestUpdate();
    }

    function onUpdate(dc as Graphics.Dc) as Void {
        var status = Status.load();
        var kind = Status.kind(status);
        if (!kind.equals("break")) {
            _starting = false;
        }

        var w = dc.getWidth();
        var h = dc.getHeight();
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();

        if (kind.equals("none") || kind.equals("idle")) {
            var text = kind.equals("none") ? Rez.Strings.NoPhone : Rez.Strings.Ready;
            drawFitted(dc, h / 2, Graphics.FONT_MEDIUM, WatchUi.loadResource(text) as String,
                w * 70 / 100, h * 45 / 100);
            return;
        }

        // The round screen is narrower near the top and bottom
        var lineWidth = w * 78 / 100;

        // What's running, in the accent colour
        dc.setColor(Colors.ACCENT, Graphics.COLOR_TRANSPARENT);
        drawLine(dc, h * 22 / 100, Status.title(status), lineWidth);

        // The countdown
        var left = Status.secondsLeft(status);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        if (left == null) {
            drawFitted(dc, h / 2, Graphics.FONT_MEDIUM, WatchUi.loadResource(Rez.Strings.Untimed) as String,
                w * 80 / 100, h * 30 / 100);
        } else {
            dc.drawText(w / 2, h / 2, Graphics.FONT_NUMBER_THAI_HOT, Status.clock(left),
                Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
        }

        // Under it: the blocked count in a round, the start button in a break
        var footer = null;
        if (kind.equals("focus") || kind.equals("untimed")) {
            footer = Lang.format(WatchUi.loadResource(Rez.Strings.Blocked) as String, [Status.blocked(status)]);
            dc.setColor(Colors.MUTED, Graphics.COLOR_TRANSPARENT);
        } else if (Status.canStartNext(status)) {
            footer = WatchUi.loadResource(_starting ? Rez.Strings.Starting : Rez.Strings.StartNext) as String;
            dc.setColor(Colors.ACCENT, Graphics.COLOR_TRANSPARENT);
        }
        if (footer != null) {
            drawLine(dc, h * 78 / 100, footer, lineWidth);
        }
    }

    // One line in the largest font it fits in whole; cut with an ellipsis only in the smallest
    private function drawLine(dc as Graphics.Dc, y as Number, text as String, width as Number) as Void {
        var fonts = [Graphics.FONT_SMALL, Graphics.FONT_TINY, Graphics.FONT_XTINY];
        for (var i = 0; i < fonts.size() - 1; i++) {
            if (dc.getTextWidthInPixels(text, fonts[i]) <= width) {
                drawFitted(dc, y, fonts[i], text, width, dc.getFontHeight(fonts[i]));
                return;
            }
        }
        var smallest = fonts[fonts.size() - 1];
        drawFitted(dc, y, smallest, text, width, dc.getFontHeight(smallest));
    }

    // Centred at y, wrapped and cut with an ellipsis to fit width x height
    private function drawFitted(dc as Graphics.Dc, y as Number, font as Graphics.FontType, text as String,
            width as Number, height as Number) as Void {
        var fitted = Graphics.fitTextToArea(text, font, width, height, true);
        dc.drawText(dc.getWidth() / 2, y, font, fitted == null ? text : fitted,
            Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
    }
}

class MainDelegate extends WatchUi.BehaviorDelegate {

    private var _view as MainView;

    function initialize(view as MainView) {
        BehaviorDelegate.initialize();
        _view = view;
    }

    function onSelect() as Boolean {
        if (Status.canStartNext(Status.load())) {
            Phone.startNext();
            _view.markStarting();
            return true;
        }
        return false;
    }

    function onTap(event as WatchUi.ClickEvent) as Boolean {
        return onSelect();
    }
}
