package com.monprojet.eventsourcingcqrsaxon.query.controllers;

import com.monprojet.eventsourcingcqrsaxon.query.dtos.AccountStatementResponseDTO;
import com.monprojet.eventsourcingcqrsaxon.query.entities.Account;
import com.monprojet.eventsourcingcqrsaxon.query.queries.GetAccountStatementQuery;
import com.monprojet.eventsourcingcqrsaxon.query.queries.GetAllAccountQuery;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.queryhandling.QueryGateway;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/query/accounts")
@CrossOrigin("*")

public class AccountQueryController {
    private QueryGateway queryGateway;

    public AccountQueryController(QueryGateway queryGateway) {
        this.queryGateway = queryGateway;
    }

    @GetMapping("/all")
    public CompletableFuture<List<Account>> getAllAccounts(){
        CompletableFuture<List<Account>> response = queryGateway.query(new GetAllAccountQuery(),
                ResponseTypes.multipleInstancesOf(Account.class));
        return response;
    }

    @GetMapping("/accountStatement/{accountId}")
    public AccountStatementResponseDTO getAccountStatement(@PathVariable String accountId){
        return queryGateway.query(new GetAccountStatementQuery(accountId),
                ResponseTypes.instanceOf(AccountStatementResponseDTO.class)).join();
    }



}
