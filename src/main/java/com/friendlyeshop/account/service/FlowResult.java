package com.friendlyeshop.account.service;

import com.friendlyeshop.account.model.Account;

public record FlowResult(String returnTo, Account account) {
}
