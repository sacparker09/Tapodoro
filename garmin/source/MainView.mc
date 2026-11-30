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
// During a pause, select (or a tap) ends it early; during a break, it starts the next round.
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
        // "Starting…" or "Resuming…" lasts until the phone says the break or pause is over
        if (!kind.equals("break") && !kind.equals("pause")) {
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
        drawTitle(dc, h * 22 / 100, Status.title(status), lineWidth);

        // The countdown, in the accent colour once a break has run over
        var left = Status.secondsLeft(status);
        dc.setColor(left != null && left < 0 ? Colors.ACCENT : Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        if (left == null) {
            drawFitted(dc, h / 2, Graphics.FONT_MEDIUM, WatchUi.loadResource(Rez.Strings.Untimed) as String,
                w * 80 / 100, h * 30 / 100);
        } else {
            var clock = Status.clock(left);
            var font = largestFitting(dc, clock,
                [Graphics.FONT_NUMBER_THAI_HOT, Graphics.FONT_NUMBER_HOT, Graphics.FONT_NUMBER_MEDIUM], w * 86 / 100);
            dc.drawText(w / 2, h / 2, font, clock, Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
        }

        // Under it: the blocked count in a round; in a pause or break, the action select (or a tap) takes
        if (kind.equals("focus") || kind.equals("untimed")) {
            dc.setColor(Colors.MUTED, Graphics.COLOR_TRANSPARENT);
            drawLine(dc, h * 78 / 100, Lang.format(WatchUi.loadResource(Rez.Strings.Blocked) as String,
                [Status.blocked(status)]), lineWidth);
        } else if (Status.canResume(status)) {
            drawAction(dc, h * 78 / 100, WatchUi.loadResource(_starting ? Rez.Strings.Resuming : Rez.Strings.BackToFocus) as String);
        } else if (Status.canStartNext(status)) {
            drawAction(dc, h * 78 / 100, WatchUi.loadResource(_starting ? Rez.Strings.Starting : Rez.Strings.StartNext) as String);
        }
    }

    // The action as an outlined button, and a mark on the edge beside the START button that does it
    private function drawAction(dc as Graphics.Dc, y as Number, text as String) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var font = largestFitting(dc, text, [Graphics.FONT_SMALL, Graphics.FONT_TINY, Graphics.FONT_XTINY], w * 66 / 100);
        var fitted = Graphics.fitTextToArea(text, font, w * 66 / 100, dc.getFontHeight(font), true);
        var shown = fitted == null ? text : fitted;
        var pad = w / 28;
        var boxWidth = dc.getTextWidthInPixels(shown, font) + 2 * pad;
        var boxHeight = dc.getFontHeight(font) + pad;
        dc.setColor(Colors.ACCENT, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(2);
        dc.drawRoundedRectangle((w - boxWidth) / 2, y - boxHeight / 2, boxWidth, boxHeight, boxHeight / 2);
        dc.drawText(w / 2, y, font, shown, Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
        // START sits at about 2 o'clock on both watches (0 degrees is 3 o'clock, counter-clockwise)
        var pen = w / 40;
        dc.setPenWidth(pen);
        dc.drawArc(w / 2, h / 2, w / 2 - pen / 2 - 1, Graphics.ARC_COUNTER_CLOCKWISE, 20, 40);
        dc.setPenWidth(1);
    }

    // "Writing · Round 2 of 4": if it doesn't fit even in the smallest font, the label is shortened
    // and the round number kept whole
    private function drawTitle(dc as Graphics.Dc, y as Number, text as String, width as Number) as Void {
        var smallest = Graphics.FONT_XTINY;
        var split = text.find(" · ");
        if (split == null || dc.getTextWidthInPixels(text, smallest) <= width) {
            drawLine(dc, y, text, width);
            return;
        }
        var detail = text.substring(split, text.length()) as String;
        var label = text.substring(0, split) as String;
        var room = width - dc.getTextWidthInPixels(detail, smallest);
        var shortLabel = Graphics.fitTextToArea(label, smallest, room, dc.getFontHeight(smallest), true);
        dc.drawText(dc.getWidth() / 2, y, smallest, (shortLabel == null ? "" : shortLabel) + detail,
            Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    // One line in the largest font it fits in whole; cut with an ellipsis only in the smallest
    private function drawLine(dc as Graphics.Dc, y as Number, text as String, width as Number) as Void {
        var font = largestFitting(dc, text, [Graphics.FONT_SMALL, Graphics.FONT_TINY, Graphics.FONT_XTINY], width);
        drawFitted(dc, y, font, text, width, dc.getFontHeight(font));
    }

    // The first of [fonts] (largest first) that [text] fits in, else the last
    private function largestFitting(dc as Graphics.Dc, text as String, fonts as Array<Graphics.FontType>,
            width as Number) as Graphics.FontType {
        for (var i = 0; i < fonts.size() - 1; i++) {
            if (dc.getTextWidthInPixels(text, fonts[i]) <= width) {
                return fonts[i];
            }
        }
        return fonts[fonts.size() - 1];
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

    // Select (or a tap) acts on what the footer offers: end a pause, or start the next round
    function onSelect() as Boolean {
        var status = Status.load();
        if (Status.canResume(status)) {
            Phone.resume();
        } else if (Status.canStartNext(status)) {
            Phone.startNext();
        } else {
            return false;
        }
        _view.markStarting();
        return true;
    }

    function onTap(event as WatchUi.ClickEvent) as Boolean {
        return onSelect();
    }
}
