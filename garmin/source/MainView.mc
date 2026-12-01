import Toybox.Graphics;
import Toybox.Lang;
import Toybox.System;
import Toybox.Time;
import Toybox.Time.Gregorian;
import Toybox.Timer;
import Toybox.WatchUi;

// Brand colours from the phone app (ui/theme/Color.kt)
(:glance)
module Colors {
    const ACCENT = 0xFF7A4D;
    const MUTED = 0xB9C3D1;
    // The progress ring's unfilled part: just visible on black
    const TRACK = 0x3B2A26;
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

        // A thin ring around the edge, filling clockwise from 12 o'clock as the round goes
        var progress = Status.roundProgress(status);
        if (progress != null) {
            drawRing(dc, progress as Float);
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

        // The time of day at the bottom, small and muted; a little lower under an action button
        var hasAction = !(kind.equals("focus") || kind.equals("untimed")) && (Status.canResume(status) || Status.canStartNext(status));
        dc.setColor(Colors.MUTED, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * (hasAction ? 92 : 89) / 100, Graphics.FONT_XTINY, clockTime(),
            Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    // "1:05 PM", or "13:05" when the watch is set to 24-hour time
    private function clockTime() as String {
        var t = Gregorian.info(Time.now(), Time.FORMAT_SHORT);
        var minutes = (t.min as Number).format("%02d");
        var hour = t.hour as Number;
        if (System.getDeviceSettings().is24Hour) {
            return Lang.format("$1$:$2$", [hour, minutes]);
        }
        var shown = hour % 12 == 0 ? 12 : hour % 12;
        return Lang.format("$1$:$2$ $3$", [shown, minutes, hour < 12 ? "AM" : "PM"]);
    }

    // A faint full track with the orange part over it. Arcs run counter-clockwise from
    // 3 o'clock in degrees, so clockwise from 12 o'clock is 90 down to 90 - 360 * progress.
    private function drawRing(dc as Graphics.Dc, progress as Float) as Void {
        var w = dc.getWidth();
        var pen = w / 60 < 3 ? 3 : w / 60;
        var radius = w / 2 - pen / 2 - 1;
        dc.setPenWidth(pen);
        dc.setColor(Colors.TRACK, Graphics.COLOR_TRANSPARENT);
        dc.drawCircle(w / 2, dc.getHeight() / 2, radius);
        var sweep = (360 * progress).toNumber();
        if (sweep > 0) {
            dc.setColor(Colors.ACCENT, Graphics.COLOR_TRANSPARENT);
            if (sweep >= 360) {
                dc.drawCircle(w / 2, dc.getHeight() / 2, radius);
            } else {
                dc.drawArc(w / 2, dc.getHeight() / 2, radius, Graphics.ARC_CLOCKWISE, 90, 90 - sweep);
            }
        }
        dc.setPenWidth(1);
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

    // "Writing · Round 2 of 4" as two lines centred on y: the label in the accent colour, and
    // "Round 2 of 4" under it, smaller and muted. A title without the separator ("Short break")
    // stays one line. The label sits higher, where the round screen is narrower.
    private function drawTitle(dc as Graphics.Dc, y as Number, text as String, width as Number) as Void {
        var split = text.find(" · ");
        if (split == null) {
            drawLine(dc, y, text, width);
            return;
        }
        var label = text.substring(0, split) as String;
        var detail = text.substring(split + 3, text.length()) as String;
        var labelWidth = width * 85 / 100;
        var labelFont = largestFitting(dc, label, [Graphics.FONT_SMALL, Graphics.FONT_TINY, Graphics.FONT_XTINY], labelWidth);
        var detailFont = largestFitting(dc, detail, [Graphics.FONT_TINY, Graphics.FONT_XTINY], width);
        var labelHeight = dc.getFontHeight(labelFont);
        var detailHeight = dc.getFontHeight(detailFont);
        var top = y - (labelHeight + detailHeight) / 2;
        drawFitted(dc, top + labelHeight / 2, labelFont, label, labelWidth, labelHeight);
        dc.setColor(Colors.MUTED, Graphics.COLOR_TRANSPARENT);
        drawFitted(dc, top + labelHeight + detailHeight / 2, detailFont, detail, width, detailHeight);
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
