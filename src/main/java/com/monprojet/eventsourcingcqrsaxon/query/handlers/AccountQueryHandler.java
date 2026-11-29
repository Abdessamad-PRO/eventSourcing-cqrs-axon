package com.monprojet.eventsourcingcqrsaxon.query.handlers;

import com.monprojet.eventsourcingcqrsaxon.query.dtos.AccountStatementResponseDTO;
import com.monprojet.eventsourcingcqrsaxon.query.entities.Account;
import com.monprojet.eventsourcingcqrsaxon.query.entities.AccountOperation;
import com.monprojet.eventsourcingcqrsaxon.query.queries.GetAccountStatementQuery;
import com.monprojet.eventsourcingcqrsaxon.query.queries.GetAllAccountQuery;
import com.monprojet.eventsourcingcqrsaxon.query.queries.WatchEventQuery;
import com.monprojet.eventsourcingcqrsaxon.query.repository.AccountRepository;
import com.monprojet.eventsourcingcqrsaxon.query.repository.OperationRepository;
import lombok.extern.slf4j.Slf4j;
import org.axonframework.queryhandling.QueryHandler;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class AccountQueryHandler {
    private AccountRepository accountRepository;
    private OperationRepository operationRepository;

    public AccountQueryHandler(AccountRepository accountRepository, OperationRepository operationRepository) {
        this.accountRepository = accountRepository;
        this.operationRepository = operationRepository;
    }
    @QueryHandler
    public List<Account> on(GetAllAccountQuery query){
        return accountRepository.findAll();
    }

    @QueryHandler
    public AccountStatementResponseDTO on(GetAccountStatementQuery query){
        Account account = accountRepository.findById(query.getAccountId()).get();
        List<AccountOperation> operations = operationRepository.findByAccountId(query.getAccountId());
        return new AccountStatementResponseDTO(account, operations);
    }


    @QueryHandler
    public AccountOperation on(WatchEventQuery query){
        return AccountOperation.builder().build();
    }


}
