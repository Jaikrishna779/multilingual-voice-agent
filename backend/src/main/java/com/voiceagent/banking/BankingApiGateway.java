package com.voiceagent.banking;

import com.voiceagent.entity.BankAccountMock;
import com.voiceagent.entity.MockTransaction;
import java.util.List;
import java.util.Optional;

/**
 * Interface designed for future integration with an authorized core banking API.
 * Local development strictly uses {@link MockBankingApiService}.
 */
public interface BankingApiGateway {

    Optional<BankAccountMock> getVerifiedAccountByCustomerPhone(Long tenantId, String phoneNumber, boolean customerAuthenticated);

    List<MockTransaction> getVerifiedTransactions(Long tenantId, Long accountId, boolean customerAuthenticated);

    List<BankAccountMock> listMockAccountsForAdmin(Long tenantId);

    List<MockTransaction> listMockTransactionsForAdmin(Long tenantId, Long accountId);
}

