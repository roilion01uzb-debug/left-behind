package dev.leftbehind.talk;

import dev.leftbehind.dream.Crossing;
import java.util.regex.Pattern;

/**
 * Asking Steve to sleep, and answering him when he asks if you'll still be here. Plain patterns, not the AI brain:
 * a crossing has to start the same way every time.
 */
final class SleepTalk {
    /** "Can you sleep?", "let's go to sleep", "lie down", "take me to the dream", "show me your home". */
    private static final Pattern ASK = Pattern.compile(
            " (?:(?:can|will|could|would) you (?:please )?(?:go to |try to |try and )?sleep"
                    + "|(?:please )?(?:go to|try to|try and) sleep"
                    + "|let us (?:go to |both )?sleep|we should (?:go to )?sleep|time to (?:go to )?sleep|time for bed"
                    + "|come (?:and )?sleep|sleep (?:next to|near|beside|by) me|lie down|go to bed|get in (?:the|a) bed"
                    + "|(?:take|bring) me (?:to|into|with you to) (?:the |your )?(?:dream|other world|old world|house of four|world that left behind|home)"
                    + "|show me (?:the |your )?(?:dream|old world|other world|world that left behind|home)"
                    + "|(?:let us|can we|we should) (?:cross|dream|go to the dream|go to your world|go to the other world)"
                    + "|dream with me|cross with me|cross over) ");
    private static final Pattern STAY_YES = Pattern.compile(
            " (?:yes|yeah|yep|of course|i will|i promise|promise|always|i am here|i will be here|i will stay|i am not going anywhere|i am staying"
                    + "|right here|not leaving|i wont leave|i will not leave|sure|okay|ok|definitely|i swear) ");
    private static final Pattern STAY_NO = Pattern.compile(
            " (?:no|nope|nah|i will not|i wont|i am leaving|i might leave|probably not|maybe not|i dont know|not sure|who knows) ");

    private SleepTalk() {}

    /** True if this was about sleeping, and he has answered. */
    static boolean handle(Talk.Ctx c, String text) {
        if (Crossing.waitingForAnswer(c.player)) {
            // A "no" wins over a "yes" in the same breath: "yes, I mean no".
            if (STAY_NO.matcher(text).find() && !text.contains(" not going anywhere ") && !text.contains(" not leaving ")
                    && !text.contains(" wont leave ") && !text.contains(" will not leave ")) {
                Crossing.promise(c.player, false);
                return true;
            }
            if (STAY_YES.matcher(text).find()) {
                Crossing.promise(c.player, true);
                return true;
            }
            return false;
        }
        if (text.contains(" do you sleep ") || text.contains(" do you ever sleep ") || text.contains(" where do you sleep ")) return false;
        if (ASK.matcher(text).find()) {
            Crossing.ask(c.player, c.steve);
            return true;
        }
        return false;
    }
}
