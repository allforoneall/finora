package com.mark1.tax.form16;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

public final class Form16Samples {

    public static final String TRACES_LAYOUT = """
            SAMPLE EMPLOYER PRIVATE LIMITED
            Form 16
            Employee Name Sample Employee
            Employee PAN / Aadhaar ABCDE1234F
            Assessment Year 2025-26
            PAN of the Deductor TAN of the Deductor
            BBBBB9999B ABCD12345E ABCDE1234F
            2025-26 01-Feb-2025 31-Mar-2025
            Certificate No. CERT123
            Q4 QWAGAVBD 219336.00 5243.00 5243.00
            PART B
            Whether opting out of taxation u/s 115BAC(1A)? No
            (a) Salary as per provisions contained in section 17(1) 219336.00
            Value of perquisites under section 17(2) (as per Form No. 12BA,
            (b) 0.00
            Profits in lieu of salary under section 17(3) (as per Form No.
            (c) 0.00
            (e) Reported total amount of salary received from other employer(s) 707306.00
            (a) Travel concession or assistance under section 10(5) 0.00
            (e) House rent allowance under section 10(13A) 0.00
            (a) Standard deduction under section 16(ia) 75000.00
            (c) Tax on employment under section 16(iii) 0.00
            6. Income chargeable under the head "Salaries" 851642.00
            Income (or admissible loss) from house property reported by
            (a) 0.00
            (b) Income under the head Other Sources offered for TDS 0.00
            9. Gross total income (6+8) 851642.00
            10. Deductions under Chapter VI-A Gross Amount Deductible Amount
            (a) 0.00 0.00
            provident fund etc. under section 80C
            (b) 0.00 0.00
            under section 80CCC
            (c) 0.00 0.00
            scheme under section 80CCD (1)
            (e) 0.00 0.00
            pension scheme under section 80CCD (1B)
            (f) 0.00 0.00
            scheme under section 80CCD (2)
            (g) 0.00 0.00
            80D
            (h) 0.00 0.00
            education under section 80E
            (k) 0.00 0.00 0.00
            under section 80G
            (l) 0.00 0.00 0.00
            under section 80TTA
            12. Total taxable income (9-11) 851642.00
            13. Tax on total income 35165.00
            14. Rebate under section 87A, if applicable 0.00
            15. Surcharge, wherever applicable 0.00
            16. Health and education cess 1407.00
            17. Tax payable (13+15+16-14) 36572.00
            FORM No.12BA
            Annexure to Form No. 16 Part B
            Salary Basic 1,16,668.00
            House Rent Allowance 58,334.00
            Special Allowance 44,334.00
            """;

    /** Made-up person and figures in the AFCAO (Indian Air Force) layout. FY 2023-24, new regime. */
    public static final String AFCAO_LAYOUT = """
             INDIAN AIR FORCE
            DETAILS OF SALARY PAID AND ANY OTHER INCOME FORM 16
            ALONGWITH TAX DEDUCTED AT SOURCE Part B
            INDIAN AIR FORCE TAN :          DELA12345B                   FY: 2023-24                  AY: 2024-25
            SERVICE NO   CS RANK NAME UNIT
            900001 A SGT SAMPLE AIRMAN 1SQN
            DOB 15-AUG-85 PAN ABCDE1234F CELL 100
            SUMMARY OF TAX DEDUCTED AT SOURCE
            Quarter Receipt No of original statement of Amount of tax Amount of tax deposited/remitted
            TDS under sub Sec(3) of Sec 200 Deducted in respect of the employee
            1 QAAAAAAA  **20000  **20000
            2 QBBBBBBB  **20000  **20000
            3 QCCCCCCC  **20000  **20000
            4 QDDDDDDD  **18156  **18156
            Certified that Income Tax of 78156 Rupees Seventy Eight Thousand One Hundred And Fifty Six Only
             Opted for Old Tax Regime NO
            1. Gross Salary
            (a) Salary (Refer Note 1)  1150000
            (b) Salary received from other Employer(s)  ******0
            2. Less: Allowances to the extent exempt u/s 10 (Refer Note-2)
            (a) Allowance exempt u/s 10(7)  ******0
            (b) House rent allowance u/s 10(13A)  ******0
            (c) Allowance exempt u/s 10(14(i))  **20000
            (d) Allowance exempt u/s 10(14(ii))  ******0
            (e) Allowance exempt u/s 10(26)/(26A)/(26AAA)  ******0
            (f) Total exemption claimed u/s 10 [ 2(a)+2(b)+2(c)+2(d)+2(e)  ******0
            3. Total Salary Received from current Employer[ 1(a) + 1(b)  - 2(f) ]   1150000
            4. Less: Standard deduction u/s 16
            (a) Standard deduction under section16(ia)  **50000
            (b) Tax on employment under section 16(iii) ******0
            5. Total deductions u/s 16  [4(a) + 4(b)]  **50000
            6. Income chargeable under head salaries ( 3 -5 )  1100000
            7. Add: Any other Income as per Sec 192(2B)
            (a) Income/Loss from House Property Sec192(B)  ******0
            (b) Income under head Other Sources  ******0
            (c) Income from Interest on PF Contribution over 5 Lakh  ***1000
            8. Total amount of other income reported [7(a)+7(b) + 7(c)]  ***1000
            9. Gross Total Income ( 6 + 8 )  1101000
            10. Deductions under Chapter VIA Gross Amount Qualifying Amount Deductible Amount
            (a) Section 80C(DSOPF/PPF/GIS/PLI/LIC/INS/HBL)  *200000
            (b) Section 80CCC  ******0
            (c) Section 80CCD(1) ******0
            (d) Total Deduction (10a+10b+10c)  ******0  ******0  ******0
            (e) Section 80CCD(1B)  ******0  ******0  ******0
            (f) Section 80CCD(2) ******0 ******0 ******0
            (g) Section 80D  ******0  ******0  ******0
            (h) Section 80E  ******0  ******0  ******0
            (j) Section 80G  ******0  ******0  ******0
            (k) Section 80TTA  ******0  ******0  ******0
                                           1 / 2
            2
            (l) Deductions under any other provision(s) of Chapter VIA
             Section 80DD  ******0  ******0  ******0
             Section 80U  ******0  ******0  ******0
            (m) Total deductions under any other provision(s) of Chap VIA  ******0  ******0  ******0
            11. Aggregate admissible deductions under Chapter VIA
                 [10(d)+10(e)+10(f)+10(g)+10(h)+10(j)+10(k)+10(m)]
            12. Total Income(9-11)  1101000
            13. Tax on Total Income  **75150
            14. Rebate u/s 87A, if applicable  ******0
            15. Balance Tax(13-14)  **75150
            16. Surcharge, wherever applicable  ******0
            17. Health and Education Cess(@4%)  ***3006
            18. Total tax payable (15+16+17)  **78156
            19. Relief under Sec 89  ******0
            20. Net tax payable(18-19)  **78156
            21. Tax deducted at source under Sec 192(1)  **78156
            22. Tax payable / refundable (20-21) or (21-20)  ******0
             VERIFICATION
            Note:
            1. # Salary as per section 17(1)
              Sl No     Nature of Salary                                         Amount
                (a)        Basic Salary  *600000
                (b)        Dearness Allowance  *300000
                (c)        Transport Allowance  **30000
                (d)        House Rent Allowance  *180000
                (e)        Children Education Allowance  ******0
                (f)         Other Allowances  **40000
             TOTAL  1150000
            Form16 No: 202324900001 Issued By: AFCAO, Subroto Park, New Delhi-110010
            """;

    private Form16Samples() {
    }

    /** A password-protected PDF whose text is {@code text}, one line per row. */
    public static byte[] pdf(String text, String password) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 7);
                stream.setLeading(11);
                stream.newLineAtOffset(30, 810);
                for (String line : text.split("\n")) {
                    stream.showText(line);
                    stream.newLine();
                }
                stream.endText();
            }
            if (password != null) {
                StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-" + password, password, new AccessPermission());
                policy.setEncryptionKeyLength(128);
                document.protect(policy);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }
}
