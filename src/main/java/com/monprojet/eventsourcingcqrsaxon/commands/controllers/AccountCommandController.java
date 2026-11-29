package com.monprojet.eventsourcingcqrsaxon.commands.controllers;

import com.monprojet.eventsourcingcqrsaxon.commands.aggregates.AccountAggregate;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.AddAccountCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.CreditAccountCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.DebitAccountCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.UpdateAccountStatusCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.dtos.AddNewAccountRequestDTO;
import com.monprojet.eventsourcingcqrsaxon.commands.dtos.CreditAccountRequestDTO;
import com.monprojet.eventsourcingcqrsaxon.commands.dtos.DebitAccountRequestDTO;
import com.monprojet.eventsourcingcqrsaxon.commands.dtos.UpdateAccountStatusRequestDTO;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.axonframework.eventhandling.DomainEventMessage;
import org.axonframework.eventsourcing.eventstore.EventStore;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;


@RestController
@RequestMapping(path="/commands/accounts")
public class AccountCommandController {
    private CommandGateway commandGateway;
    private EventStore eventStore;

    public AccountCommandController(CommandGateway commandGateway, EventStore eventStore) {
        this.commandGateway = commandGateway;
        this.eventStore = eventStore;
    }

    @PostMapping(path = "/add")
    public CompletableFuture<String> addNewAccount(@RequestBody AddNewAccountRequestDTO request){
        CompletableFuture<String> response = commandGateway.send(new AddAccountCommand(
                UUID.randomUUID().toString(),
                request.initialBalance(),
                request.currency()
        ));
        return response;
    }

    @PostMapping("/debit")
    public CompletableFuture<String> debitAccount(@RequestBody DebitAccountRequestDTO request){
        CompletableFuture<String> result = this.commandGateway.send(new DebitAccountCommand(
                request.accountId(),
                request.amount(),
                request.currency()
        ));
        return result;
    }
    @PostMapping("/credit")
    public CompletableFuture<String> creditAccount(@RequestBody CreditAccountRequestDTO request){
        CompletableFuture<String> response = this.commandGateway.send(new CreditAccountCommand(
                request.accountId(),
                request.amount(),
                request.currency()
        ));
        return response;
    }

    @PutMapping("/updateStatus")
    public CompletableFuture<String> updateStatus(@RequestBody UpdateAccountStatusRequestDTO request){
        CompletableFuture<String> response = this.commandGateway.send(new UpdateAccountStatusCommand(
                request.accountId(),
                request.status()
        ));
        return response;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> exceptionHandler(Exception exception){
        return new ResponseEntity<String>(exception.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
    }
    @GetMapping("/events/{accountId}")
    public List<Object> eventStore(@PathVariable String accountId) {
        return eventStore.readEvents(accountId)
                .asStream()
                .<Object>map(DomainEventMessage::getPayload)
                .toList();
    }



}