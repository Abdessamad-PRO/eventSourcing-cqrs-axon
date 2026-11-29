package com.monprojet.eventsourcingcqrsaxon.query.dtos;

import com.monprojet.eventsourcingcqrsaxon.query.entities.Account;
import com.monprojet.eventsourcingcqrsaxon.query.entities.AccountOperation;

import java.util.List;

public record AccountStatementResponseDTO(
        Account account, List<AccountOperation> operations
) {
}
