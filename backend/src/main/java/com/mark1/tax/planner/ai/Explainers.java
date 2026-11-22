package com.mark1.tax.planner.ai;

import com.mark1.tax.engine.Money;
import com.mark1.tax.planner.PlannerRules;
import com.mark1.tax.planner.PlannerRules.CapitalGains;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Short, fixed explanations of common topics, with rates taken from the rule file rather than written in. */
@Component
public class Explainers {

    private record Topic(List<String> keys, String answer) {
    }

    private final List<Topic> topics;

    public Explainers(PlannerRules rules) {
        CapitalGains cg = rules.capitalGains();
        String stcg = plain(cg.equityShortTermPercent());
        String ltcg = plain(cg.longTermPercent());
        String exemption = Money.format(cg.equityLongTermExemption());
        PlannerRules.Loans loans = rules.loans();
        topics = List.of(
                new Topic(List.of("ltcg", "long term capital", "long-term capital"),
                        "Long-term capital gains are profits on investments held long enough: more than 12 months for listed shares and "
                                + "equity funds, 24 months for most others. Equity long-term gains are taxed at " + ltcg + "% after the first "
                                + exemption + " each financial year, plus 4% cess."),
                new Topic(List.of("stcg", "short term capital", "short-term capital"),
                        "Short-term capital gains come from selling sooner than the long-term period. On listed shares and equity funds "
                                + "they're taxed at " + stcg + "% plus cess. Debt funds bought from April 2023 are taxed at your slab rate "
                                + "however long you hold them."),
                new Topic(List.of("exit load"),
                        "An exit load is a fee some mutual funds charge if you redeem within a set period, often 1% within a year for "
                                + "equity funds. It comes out of what you receive, and the planner counts it as a cost."),
                new Topic(List.of("stt", "securities transaction"),
                        "Securities Transaction Tax is charged on every sale on an exchange: 0.1% on shares held for delivery and 0.001% "
                                + "when you redeem an equity mutual fund. It can't be claimed back against the gain."),
                new Topic(List.of("grandfather", "31 jan", "2018"),
                        "For equity bought on or before 31 January 2018, gains made before that date aren't taxed: the cost is raised "
                                + "to the price on 31 January 2018 (capped at the sale price). Add that price to the purchase lot to use it."),
                new Topic(List.of("loan against mutual", "loan against fund", "lamf", "pledge"),
                        "A loan against mutual funds lets you borrow by pledging units instead of selling them, typically up to "
                                + plain(loans.againstFunds().equityLtvPercent()) + "% of equity fund value and "
                                + plain(loans.againstFunds().debtLtvPercent()) + "% of debt fund value. Your money stays invested, but "
                                + "if the market falls far enough the lender asks for more units or cash."),
                new Topic(List.of("loan against share", "margin call"),
                        "A loan against shares works like a loan against funds, usually up to " + plain(loans.againstShares().equityLtvPercent())
                                + "% of the shares' value. A sharp market fall can trigger a margin call, where you must add security or repay quickly."),
                new Topic(List.of("emergency fund"),
                        "An emergency fund is money kept somewhere safe and instant, like a liquid fund or savings account, to cover about "
                                + "six months of expenses. It means a surprise bill doesn't force you to sell investments at a bad time."),
                new Topic(List.of("stp", "systematic transfer", "lump sum", "lumpsum"),
                        "With a systematic transfer plan you park a lump sum in a liquid fund and move a fixed part into equity each month. "
                                + "It lowers the risk of investing everything just before a fall, at the cost of a little growth when markets rise."),
                new Topic(List.of("sip", "systematic investment"),
                        "A SIP invests a fixed amount every month. It builds the habit, and buying through ups and downs averages your cost."),
                new Topic(List.of("index fund", "nifty", "sensex"),
                        "An index fund simply holds every company in an index like the Nifty 50, so costs are very low and you get the "
                                + "market's return, no better and no worse."),
                new Topic(List.of("tax harvest", "harvest"),
                        "Tax-gain harvesting means selling and rebuying equity to book up to " + exemption + " of long-term gains each year "
                                + "tax-free, which raises your cost for the future. The withdrawal planner uses this exemption first.")
        );
    }

    public Optional<String> explain(String question) {
        String text = question.toLowerCase(Locale.ROOT);
        return topics.stream().filter(topic -> topic.keys().stream().anyMatch(text::contains)).map(Topic::answer).findFirst();
    }

    private static String plain(java.math.BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
