import Toybox.Lang;

// Message keys, shared with GarminLink.kt in the phone app
(:background :glance)
module Protocol {
    // Phone to watch: the status
    const KIND = "k";             // "idle", "focus", "pause", "break" or "untimed"
    const TITLE = "t";            // "Writing · Round 2 of 4", "Short break", …
    const UNTIL = "u";            // when the round or break ends, in epoch seconds; 0 if never
    const BLOCKED = "b";          // blocked openings this round
    const CAN_START_NEXT = "n";   // true during a break: the next round can start early
    const CAN_RESUME = "r";       // true during a pause: it can end early ("Back to focus")
    const ROUND_START = "s";      // a timed round's start and end, in epoch seconds, for the
    const ROUND_END = "e";        // progress ring; missing from older phone apps

    // Watch to phone
    const ACTION = "a";
    const ACTION_NEXT = "next";
    const ACTION_SYNC = "sync";
    const ACTION_RESUME = "resume";
}
