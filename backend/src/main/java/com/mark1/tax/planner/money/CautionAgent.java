package com.mark1.tax.planner.money;

import java.util.ArrayList;
import java.util.List;

/** Common mistakes worth naming for this person. */
final class CautionAgent {

    private CautionAgent() {
    }

    static List<String> avoid(Situation s) {
        List<String> avoid = new ArrayList<>();
        if (s.surplus().signum() > 0 || s.savings().signum() > 0) {
            avoid.add("Leaving surplus cash in a savings account, where it earns less than inflation.");
        }
        if (s.profile().wantsMaxReturns()) {
            avoid.add("Chasing maximum returns with sectoral, thematic or small-cap-heavy funds. A diversified mix gives "
                    + "better returns for the risk you take.");
        }
        avoid.add("Stopping SIPs when markets fall. Those months buy the most units.");
        avoid.add("Mixing insurance with investment: ULIPs, endowment and money-back plans.");
        avoid.add("Holding too many funds, or picking funds by last year's returns.");
        if (s.profile().mentions().contains("crypto")) {
            avoid.add("Putting more into crypto than you could afford to lose entirely.");
        }
        return avoid;
    }
}
