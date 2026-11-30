package com.barangay.service;

import com.barangay.dto.PaymentMethodResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The payment options the barangay accepts (FR3.2): GCash, Maya, bank transfer and cash.
 * The account details live in application.properties so the barangay can change them without a rebuild.
 */
@Component
public class PaymentMethodCatalog {

    private final PaymentMethodResponse gcash;
    private final PaymentMethodResponse maya;
    private final PaymentMethodResponse bank;
    private final PaymentMethodResponse cash;

    public PaymentMethodCatalog(
            @Value("${app.payment.gcash.account-name:Cogon Barangay Hall}") String gcashName,
            @Value("${app.payment.gcash.account-number:0917-000-0000}") String gcashNumber,
            @Value("${app.payment.maya.account-name:Cogon Barangay Hall}") String mayaName,
            @Value("${app.payment.maya.account-number:0917-000-0000}") String mayaNumber,
            @Value("${app.payment.bank.bank-name:Land Bank of the Philippines}") String bankName,
            @Value("${app.payment.bank.account-name:Barangay Cogon}") String bankAccountName,
            @Value("${app.payment.bank.account-number:0000-0000-00}") String bankAccountNumber,
            @Value("${app.payment.cash.instructions:Pay in person at the Barangay Cogon hall (Mon-Fri, 8am-5pm) and keep your receipt.}") String cashInstructions) {
        this.gcash = new PaymentMethodResponse("GCASH", "GCash", gcashName, gcashNumber,
                "Send the fee to this GCash number, then enter the reference number from your receipt.", true);
        this.maya = new PaymentMethodResponse("MAYA", "Maya", mayaName, mayaNumber,
                "Send the fee to this Maya number, then enter the reference number from your receipt.", true);
        this.bank = new PaymentMethodResponse("BANK_TRANSFER", "Bank transfer", bankAccountName, bankAccountNumber,
                "Deposit or transfer the fee to " + bankName + ", then enter the reference number from your receipt.", true);
        this.cash = new PaymentMethodResponse("CASH", "Cash at barangay hall", null, null,
                cashInstructions, false);
    }

    public List<PaymentMethodResponse> all() {
        return List.of(gcash, maya, bank, cash);
    }

    public boolean isValidCode(String code) {
        return code != null && all().stream().anyMatch(m -> m.code().equals(code));
    }
}
