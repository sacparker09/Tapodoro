import Toybox.Graphics;
import Toybox.Lang;
import Toybox.WatchUi;

// One line in the glance list: "Writing · Round 2 of 4" over "12 min"
(:glance)
class StatusGlance extends WatchUi.GlanceView {

    function initialize() {
        GlanceView.initialize();
    }

    function onUpdate(dc as Graphics.Dc) as Void {
        var status = Status.load();
        var kind = Status.kind(status);
        var top = WatchUi.loadResource(Rez.Strings.AppName) as String;
        var bottom;
        var bottomFont = Graphics.FONT_GLANCE;
        if (kind.equals("none")) {
            bottom = WatchUi.loadResource(Rez.Strings.GlanceNoPhone) as String;
        } else if (kind.equals("idle")) {
            bottom = WatchUi.loadResource(Rez.Strings.Ready) as String;
        } else {
            top = Status.title(status);
            var left = Status.secondsLeft(status);
            if (left == null) {
                bottom = WatchUi.loadResource(Rez.Strings.Untimed) as String;
            } else {
                bottom = minutes(left);
                bottomFont = Graphics.FONT_GLANCE_NUMBER;
            }
        }

        var w = dc.getWidth();
        var h = dc.getHeight();
        // The glance card is clipped by the round edge on the right, the top line most: keep clear of it
        drawLine(dc, h / 4, Graphics.COLOR_WHITE, Graphics.FONT_GLANCE, top, w * 72 / 100);
        drawLine(dc, h * 3 / 4, Colors.ACCENT, bottomFont, bottom, w * 85 / 100);
    }

    // One line; text that doesn't fit tries the smallest font, then is cut with an ellipsis
    private function drawLine(dc as Graphics.Dc, y as Number, color as Number, font as Graphics.FontType,
            text as String, w as Number) as Void {
        if (font != Graphics.FONT_GLANCE_NUMBER && dc.getTextWidthInPixels(text, font) > w) {
            font = Graphics.FONT_XTINY;
        }
        // One line only: the glance has room for two, one each
        var fitted = Graphics.fitTextToArea(text, font, w, dc.getFontHeight(font), true);
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        dc.drawText(0, y, font, fitted == null ? text : fitted,
            Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    // "12 min", or "<1 min" in the last minute, as the phone's notification shows it
    private function minutes(seconds as Number) as String {
        if (seconds < 0) {
            // An ended break, in minutes over: "-1 min", "-2 min"
            return "-" + Lang.format(WatchUi.loadResource(Rez.Strings.Minutes) as String, [(59 - seconds) / 60]);
        }
        if (seconds < 60) {
            return WatchUi.loadResource(Rez.Strings.UnderAMinute) as String;
        }
        return Lang.format(WatchUi.loadResource(Rez.Strings.Minutes) as String, [(seconds + 59) / 60]);
    }
}
