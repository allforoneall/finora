package com.mark1.tax.planner.importer;

import com.mark1.tax.form16.Form16PasswordException;
import com.mark1.tax.planner.PlannerController.PlannerInputException;
import com.mark1.tax.planner.importer.CasParser.CasImport;
import com.mark1.tax.planner.market.AmfiNavService;
import com.mark1.tax.planner.market.AmfiNavService.FundNav;
import com.mark1.tax.planner.portfolio.HoldingKind;
import com.mark1.tax.planner.portfolio.Portfolio.Holding;
import com.mark1.tax.planner.portfolio.Portfolio.PriceSource;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CasParserTest {

    private static final String STATEMENT = """
            Consolidated Account Statement
            01-Jan-2019 To 15-Nov-2026
            Email Id: someone@example.com
            Folio No: 1234567 / 89       PAN: ABCDE1234F     KYC: OK  PAN: OK
            RANDOM INVESTOR
            PPFAS Mutual Fund
            PP001ZG-Parag Parikh Flexi Cap Fund - Direct Plan Growth - ISIN: INF879O01027(Advisor: DIRECT) Registrar : CAMS
            Opening Unit Balance: 0.000
            10-Feb-2020 Purchase - via Internet 10,000.00 333.333 30.0000 333.333
            10-Feb-2020 *** Stamp Duty *** 0.50
            10-Mar-2021 Systematic Investment 5,000.00 125.000 40.0000 458.333
            05-Jun-2023 Redemption (12,000.00) (200.000) 60.0000 258.333
            Closing Unit Balance: 258.333 NAV on 14-Nov-2026: INR 94.4817 Cost Value: INR 9,000.00 Market Value on 14-Nov-2026: INR 24,407.72
            Folio No: 7654321       PAN: ABCDE1234F
            PP001ZG-Parag Parikh Flexi Cap Fund - Direct Plan Growth - ISIN: INF879O01027(Advisor: DIRECT) Registrar : CAMS
            Opening Unit Balance: 0.000
            01-Aug-2024 Purchase 8,000.00 100.000 80.0000 100.000
            Closing Unit Balance: 100.000 NAV on 14-Nov-2026: INR 94.4817
            HDFC Mutual Fund
            H123-HDFC Short Term Debt Fund - Direct Growth
            ISIN: INF179K01XYZ(Advisor: DIRECT) Registrar : CAMS
            Opening Unit Balance: 0.000
            02-Jan-2022 Purchase 50,000.00 1,000.000 50.0000 1,000.000
            Closing Unit Balance: 1,000.000 NAV on 14-Nov-2026: INR 61.2000
            Axis Mutual Fund
            K01-Axis Bluechip Fund - Regular Growth - ISIN: INF846K01164(Advisor: ARN-0000) Registrar : KFINTECH
            Opening Unit Balance: 120.500
            02-Jan-2020 Purchase 5,000.00 100.000 50.0000 220.500
            Closing Unit Balance: 220.500 NAV on 14-Nov-2026: INR 70.0000
            ICICI Prudential Mutual Fund
            I01-ICICI Prudential Liquid Fund - Direct Growth - ISIN: INF109K01VQ1(Advisor: DIRECT) Registrar : CAMS
            Opening Unit Balance: 0.000
            02-Jan-2020 Purchase 5,000.00 20.000 250.0000 20.000
            03-Jan-2021 Redemption (6,000.00) (20.000) 300.0000 0.000
            Closing Unit Balance: 0.000 NAV on 14-Nov-2026: INR 390.0000
            """;

    private static final FundNav PARAG = new FundNav("122639", "Parag Parikh Flexi Cap Fund - Direct Plan - Growth",
            "Equity Scheme - Flexi Cap Fund", new BigDecimal("94.4817"), LocalDate.of(2026, 11, 16), List.of("INF879O01027"));

    private static Optional<FundNav> amfi(String isin) {
        return Optional.ofNullable(Map.of("INF879O01027", PARAG).get(isin));
    }

    @Test
    void rebuildsLotsOldestSoldFirstAndMergesFolios() {
        CasImport result = CasParser.parseText(STATEMENT, CasParserTest::amfi);

        assertThat(result.from()).isEqualTo(LocalDate.of(2019, 1, 1));
        assertThat(result.to()).isEqualTo(LocalDate.of(2026, 11, 15));
        Holding parag = result.holdings().get(0);
        assertThat(parag.id()).isEqualTo("cas-INF879O01027");
        assertThat(parag.amfiCode()).isEqualTo("122639");
        assertThat(parag.priceSource()).isEqualTo(PriceSource.AMFI);
        assertThat(parag.kind()).isEqualTo(HoldingKind.EQUITY_FUND);
        // 200 units redeemed come out of the Feb 2020 lot; the second folio's lot is added.
        assertThat(parag.lots()).hasSize(3);
        assertThat(parag.lots().get(0).units()).isEqualByComparingTo("133.333");
        assertThat(parag.lots().get(0).date()).isEqualTo(LocalDate.of(2020, 2, 10));
        assertThat(parag.lots().get(1).units()).isEqualByComparingTo("125");
        assertThat(parag.lots().get(2).price()).isEqualByComparingTo("80");
        assertThat(parag.units()).isEqualByComparingTo("358.333");
    }

    @Test
    void usesTheStatementNavWhenAmfiDoesNotListTheScheme() {
        CasImport result = CasParser.parseText(STATEMENT, CasParserTest::amfi);

        Holding debt = result.holdings().get(1);
        assertThat(debt.name()).isEqualTo("HDFC Short Term Debt Fund - Direct Growth");
        assertThat(debt.kind()).isEqualTo(HoldingKind.DEBT_FUND);
        assertThat(debt.priceSource()).isEqualTo(PriceSource.STATEMENT);
        assertThat(debt.currentPrice()).isEqualByComparingTo("61.2");
        assertThat(debt.priceAsOf()).isEqualTo(LocalDate.of(2026, 11, 14));
    }

    @Test
    void skipsSchemesWithUndatedUnitsAndIgnoresClosedOnes() {
        CasImport result = CasParser.parseText(STATEMENT, CasParserTest::amfi);

        assertThat(result.holdings()).hasSize(2);
        assertThat(result.skipped()).singleElement().satisfies(s -> {
            assertThat(s.name()).isEqualTo("Axis Bluechip Fund - Regular Growth");
            assertThat(s.reason()).contains("120.5 units");
        });
        assertThat(result.toString()).doesNotContain("ABCDE1234F").doesNotContain("someone@example.com");
    }

    @Test
    void readsALockedPdfAndFallsBackToStatementNavsWhenAmfiIsOff() throws Exception {
        byte[] pdf = pdf(STATEMENT, "secret12");
        String out = System.getProperty("cas.sample.out");
        if (out != null) {
            Files.write(Path.of(out), pdf);
        }
        CasParser parser = new CasParser(new AmfiNavService("http://localhost/none", false));

        assertThatThrownBy(() -> parser.parse(pdf, null)).isInstanceOf(Form16PasswordException.class);
        CasImport result = parser.parse(pdf, "secret12");
        assertThat(result.holdings()).hasSize(2);
        assertThat(result.holdings().get(0).priceSource()).isEqualTo(PriceSource.STATEMENT);
        assertThat(result.holdings().get(0).units()).isEqualByComparingTo("358.333");
        assertThat(result.warnings()).anyMatch(w -> w.contains("AMFI weren't reachable"));
    }

    private static byte[] pdf(String text, String password) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                content.setLeading(11);
                content.newLineAtOffset(30, 800);
                for (String line : text.split("\n")) {
                    content.showText(line);
                    content.newLine();
                }
                content.endText();
            }
            StandardProtectionPolicy policy = new StandardProtectionPolicy(password + "-owner", password, new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            document.save(bytes);
            return bytes.toByteArray();
        }
    }

    @Test
    void explainsDepositoryAndSummaryStatements() {
        assertThatThrownBy(() -> CasParser.parseText("NSDL Consolidated Account Statement\nINE009A01021 INFOSYS 60", CasParserTest::amfi))
                .isInstanceOf(PlannerInputException.class).hasMessageContaining("CAMS or KFintech");
        assertThatThrownBy(() -> CasParser.parseText("""
                Consolidated Account Statement
                PP001ZG-Parag Parikh Flexi Cap Fund - ISIN: INF879O01027 Registrar : CAMS
                Closing Unit Balance: 10.000 NAV on 14-Nov-2026: INR 94.4817
                """, CasParserTest::amfi))
                .isInstanceOf(PlannerInputException.class).hasMessageContaining("\"Detailed\"");
    }

    /** Layouts seen in a real CAMS V3.5 detailed statement. */
    private static final String CAMS_V35 = """
            Consolidated Account Statement
            20-Jan-2021 To 18-Nov-2026
            Date Transaction Amount Units Price                      Unit
            (INR) (INR) Balance
            Bandhan Mutual Fund
            Folio No: 1111111 / 11 PAN: AAAAA0000A KYC: OK  PAN: OK
            Some Investor
            GD215-Bandhan Value Fund-Direct Plan-Growth ( Formerly Known as Bandhan Sterling Value Fund-Direct Plan-Growth) (Non-Demat) - ISIN: Registrar : CAMS
            INF194K01Z85(Advisor: INZ000240532)
             Nominee 1:  Nominee 2:  Nominee 3:
             Opening Unit Balance: 0.000
            04-Jan-2022 Systematic Purchase Distributor/PAYTMMU 100.00 1.000 99.980 1.000
            05-Jan-2022 ***Address Updated from KRA Data***
            05-May-2022 Systematic Purchase Instalment No - 5/482 Distributor/PAYTMMU 100.00 1.049 95.330 2.049
            03-Jul-2024 ***Cancelled***
            Closing Unit Balance: 2.049 NAV on 17-Nov-2026: INR 175.795 Total Cost Value: 200.00 Market Value on 17-Nov-2026: INR 360.20
            HDFC Mutual Fund
            Folio No: 2222222 / 22 PAN: AAAAA0000A KYC: OK  PAN: OK
            Some Investor
            HINSPT-HDFC BSE Sensex Index Fund - Direct Plan - Growth Option (erstwhile HDFC Index Fund - Sensex Plus Plan merged) (Non-Demat) - Registrar : CAMS
            ISIN: INF179K01WN9(Advisor: INZ000240532)
             Opening Unit Balance: 0.000
            06-Jun-2022 SIP Purchase Instalment No - 1 - via HDFCMFOnline 349.98 0.684 511.4258 0.684
            06-Jun-2022 *** Stamp Duty *** 0.02
            Page 2 of 7
            CAMSCASWS-1811262015 Version:V3.5 Live-1018
            Consolidated Account Statement
            20-Jan-2021 To 18-Nov-2026
            Date Transaction Amount Units Price                      Unit
            (INR) (INR) Balance
            24-Apr-2024 SIP Purchase-BSE - Instalment No - 19 Online 349.98 0.507 689.6431 1.191
            Closing Unit Balance: 1.191 NAV on 17-Nov-2026: INR 790.5203 Total Cost Value: 700.00 Market Value on 17-Nov-2026: INR 941.51
            MOTILAL OSWAL MUTUAL FUND
            Folio No: 333333333333 / 0 PAN: AAAAA0000A KYC: OK  PAN: OK
            SOME INVESTOR
            127LCGDG-Motilal Oswal Large Cap Fund - Direct Plan Growth (Non Demat) - ISIN: INF247L01CE3(Advisor: INZ000240532) Registrar :
            KFINTECH
             Opening Unit Balance: 0.000
            03-Sep-2025 Systematic Investment Existing Folio with SIP (1) 11,999.40 852.000 14.0838 852.000
            03-Sep-2025 *** Stamp Duty *** 0.60
            Closing Unit Balance: 852.000 NAV on 17-Nov-2026: INR 14.8877 Total Cost Value: 12,000.00 Market Value on 17-Nov-2026: INR 12,684.32
            """;

    @Test
    void readsTheCamsV35DetailedLayout() {
        CasImport result = CasParser.parseText(CAMS_V35, isin -> Optional.empty());

        assertThat(result.skipped()).isEmpty();
        assertThat(result.holdings()).extracting(Holding::name).containsExactly(
                "Bandhan Value Fund-Direct Plan-Growth",
                "HDFC BSE Sensex Index Fund - Direct Plan - Growth Option",
                "Motilal Oswal Large Cap Fund - Direct Plan Growth");
        assertThat(result.holdings()).extracting(Holding::id)
                .containsExactly("cas-INF194K01Z85", "cas-INF179K01WN9", "cas-INF247L01CE3");
        assertThat(result.holdings().get(0).lots()).hasSize(2);
        assertThat(result.holdings().get(1).lots()).extracting(lot -> lot.date())
                .containsExactly(LocalDate.of(2022, 6, 6), LocalDate.of(2024, 4, 24));
        assertThat(result.holdings().get(2).units()).isEqualByComparingTo("852");
        // 11,999.40 invested plus 0.60 stamp duty.
        assertThat(result.holdings().get(2).cost()).isCloseTo(new BigDecimal("12000.00"), org.assertj.core.data.Offset.offset(new BigDecimal("0.01")));
    }

    @Test
    void explainsTheBalancesOnlySummaryCasInsteadOfFindingNothing() {
        String summary = """
                Consolidated Account Summary
                As on 18-Nov-2026
                Folio No. ISIN Scheme Name Cost Value Unit Balance NAV Date NAV Market Value Registrar
                (INR) (INR) (INR)
                1111111/11 INF194KB1AL4 GD340 - Bandhan Small Cap Fund-Direct 2,38,024.000 4,547.841 17-Nov-2026 56.781 2,58,230.96 CAMS
                Plan-Growth (Non-Demat)
                222222222222/0INF247L01CE3 127LCGDG - Motilal Oswal Large Cap Fund - 1,65,000.000 11,792.095 17-Nov-2026 14.8877 1,75,557.17 KFINTECH
                Direct Plan Growth (Non Demat)
                Total 4,03,024.00 4,33,788.13
                """;
        assertThatThrownBy(() -> CasParser.parseText(summary, CasParserTest::amfi))
                .isInstanceOf(PlannerInputException.class)
                .hasMessageContaining("Consolidated Account Summary")
                .hasMessageContaining("your 2 funds")
                .hasMessageContaining("\"Detailed\"");
    }
}
