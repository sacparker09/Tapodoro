import Toybox.Application;
import Toybox.Background;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.System;
import Toybox.WatchUi;

(:background :glance)
class TapodoroApp extends Application.AppBase {

    function initialize() {
        AppBase.initialize();
    }

    (:typecheck([disableBackgroundCheck, disableGlanceCheck]))
    function getInitialView() as [WatchUi.Views] or [WatchUi.Views, WatchUi.InputDelegates] {
        // While open, status arrives here directly
        Communications.registerForPhoneAppMessages(method(:onPhoneMessage));
        // While closed, the background service keeps the glance up to date
        Background.registerForPhoneAppMessageEvent();
        Phone.requestSync();
        var view = new MainView();
        return [view, new MainDelegate(view)];
    }

    (:glance :typecheck(disableBackgroundCheck))
    function getGlanceView() as [WatchUi.GlanceView] or [WatchUi.GlanceView, WatchUi.GlanceViewDelegate] or Null {
        return [new StatusGlance()];
    }

    (:typecheck([disableBackgroundCheck, disableGlanceCheck]))
    function getServiceDelegate() as [System.ServiceDelegate] {
        return [new BackgroundService()];
    }

    function onPhoneMessage(message as Communications.PhoneAppMessage) as Void {
        Status.save(message.data);
        WatchUi.requestUpdate();
    }

    // A status the background service received while the app was closed
    function onBackgroundData(data as Application.PersistableType) as Void {
        Status.save(data);
        WatchUi.requestUpdate();
    }
}

(:background)
class BackgroundService extends System.ServiceDelegate {

    function initialize() {
        ServiceDelegate.initialize();
    }

    function onPhoneAppMessage(message as Communications.PhoneAppMessage) as Void {
        Background.exit(message.data as Application.PersistableType);
    }
}
