package com.specmorrow.account.api;

import java.util.List;

import com.specmorrow.account.service.AccountMutationService;
import com.specmorrow.account.service.AccountQueryService;
import com.specmorrow.api.AccountApi;
import com.specmorrow.dto.AccountDto;
import com.specmorrow.dto.CreateAccountRequest;
import com.specmorrow.dto.UpdateAccountRequest;
import com.specmorrow.dto.UpdateOwnProfileRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class AccountController implements AccountApi {
    private final AccountQueryService queries;
    private final AccountMutationService mutations;

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public List<AccountDto> listAccounts() {
        return queries.list();
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public AccountDto createAccount(final CreateAccountRequest request) {
        return mutations.create(request);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public AccountDto updateAccount(final UpdateAccountRequest request) {
        return mutations.update(request, currentAccountId());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public AccountDto getMyAccount() {
        return queries.get(currentAccountId());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public AccountDto updateMyAccount(final UpdateOwnProfileRequest request) {
        return mutations.updateOwnProfile(currentAccountId(), request);
    }

    private String currentAccountId() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
