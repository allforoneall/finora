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

    /**
     * Made-up Part B as payroll software prints it: no "PART B" heading, rupee prefixes, Indian digit grouping,
     * no 115BAC question and no Part A. Old regime (HRA and 80C claimed), FY 2025-26, figures add up.
     */
    public static final String PAYROLL_LAYOUT = """
            ACME PAYROLL SERVICES
            Form No. 16 - Details of salary paid and tax deducted
            Name of the Employer: Sample Traders LLP
            Employee Name: Sample Worker
            PAN of the Employee: ABCDE1234F
            Assessment Year: 2026-27
            1. Gross Salary
               Salary as per provisions contained in Sec. 17(1)        Rs. 12,00,000.00
               Value of perquisites u/s 17(2)                           Rs. 0.00
               Profits in lieu of salary u/s 17(3)                      Rs. 0.00
               Total Gross Salary                                       Rs. 12,00,000.00
            2. Less: Allowances exempt u/s 10
               House rent allowance u/s 10(13A)                         Rs. 1,20,000.00
               Total exemption claimed u/s 10                           Rs. 1,20,000.00
            3. Total salary received from current employer              Rs. 10,80,000.00
            4. Deductions u/s 16
               Standard deduction u/s 16(ia)                            Rs. 50,000.00
               Professional tax u/s 16(iii)                             Rs. 2,400.00
            5. Total deductions under section 16                        Rs. 52,400.00
            6. Income chargeable under the head "Salaries"              Rs. 10,27,600.00
            7. Gross total income                                       Rs. 10,27,600.00
            8. Deductions under Chapter VI-A
               Life insurance, PPF, ELSS - section 80C                  Rs. 1,50,000.00
               Health insurance premium - section 80D                   Rs. 25,000.00
            9. Aggregate of deductible amount under Chapter VI-A        Rs. 1,75,000.00
            10. Total taxable income                                    Rs. 8,52,600.00
            11. Tax on total income                                     Rs. 83,020.00
            12. Rebate u/s 87A                                          Rs. 0.00
            13. Surcharge                                               Rs. 0.00
            14. Health and Education Cess @ 4%                          Rs. 3,320.80
            15. Tax payable (11+13+14-12)                               Rs. 86,340.80
            16. Tax deducted at source u/s 192(1)                       Rs. 86,340.80
            """;

    /**
     * Made-up Form 130 under the Income-tax Act, 2025, laid out as its FAQ describes: Part A identities, Part B the
     * TDS summary, Part C Annexure-I the salary computation. New regime for Tax Year 2026-27 on Rs. 15 lakh.
     */
    public static final String FORM_130 = """
            FORM NO. 130
            [See rule 215(1)]
            Certificate under section 395(4)(b) of the Income-tax Act, 2025 for tax deducted at source on salary paid to an employee under section 392(1)
            PART A
            Name and address of the Employer: Sample Infotech Pvt Ltd
            TAN of the Employer: MUMS12345B
            PAN of the Employee: ABCDE1234F
            Tax Year 2026-27
            PART B
            Summary of amount paid or credited and tax deducted
            Total amount paid or credited 15,00,000.00   Tax deducted 97,500.00
            PART C
            Annexure-I
            1. Gross Salary
               (a) Salary as per provisions of the Act                    15,00,000.00
               (b) Value of perquisites                                    0.00
               (c) Profits in lieu of salary                               0.00
            2. Standard deduction                                          75,000.00
            3. Income chargeable under the head "Salaries"                 14,25,000.00
            4. Gross total income                                          14,25,000.00
            5. Total taxable income                                        14,25,000.00
            6. Tax on total income                                         93,750.00
            7. Health and education cess                                   3,750.00
            8. Tax payable                                                 97,500.00
            9. Relief under section 157                                    0.00
            10. Tax deducted at source under section 392                   97,500.00
            """;

    /** Made-up TRACES Part A on its own: the TDS certificate without the salary breakup. */
    public static final String PART_A_ONLY = """
            FORM NO. 16
            [See rule 31(1)(a)]
            PART A
            Certificate under section 203 of the Income-tax Act, 1961 for tax deducted at source on salary
            Certificate No. CERT456
            Employee PAN / Aadhaar ABCDE1234F
            Assessment Year 2026-27
            Q1 QAAAAAAA 300000.00 20000.00 20000.00
            Q2 QBBBBBBB 300000.00 20000.00 20000.00
            Q3 QCCCCCCC 300000.00 20000.00 20000.00
            Q4 QDDDDDDD 300000.00 26340.80 26340.80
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
