package com.monprojet.eventsourcingcqrsaxon.commands.aggregates;

import com.monprojet.eventsourcingcqrsaxon.commands.commands.AddAccountCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.CreditAccountCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.DebitAccountCommand;
import com.monprojet.eventsourcingcqrsaxon.commands.commands.UpdateAccountStatusCommand;
import com.monprojet.eventsourcingcqrsaxon.enums.AccountStatus;
import com.monprojet.eventsourcingcqrsaxon.events.*;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.modelling.command.AggregateLifecycle;
import org.axonframework.spring.stereotype.Aggregate;
@Slf4j
@Aggregate
public class AccountAggregate {
    @AggregateIdentifier
    private String accountId;
    private double balance;
    private String currency;
    private AccountStatus status;

    public AccountAggregate() {
    }
    @CommandHandler
    public AccountAggregate(AddAccountCommand Command) {
        log.info("########### AddAccountCommand Received ################");
        if(Command.getInitialBalance()<=6) throw new IllegalArgumentException("Balance must be positive");
        AggregateLifecycle.apply(new AccountCreatedEvent(
                Command.getId(),
                Command.getInitialBalance(),
                AccountStatus.CREATED,
                Command.getCurrency()
        ));
        AggregateLifecycle.apply(new AccountActivatedEvent(
                Command.getId(),
                AccountStatus.ACTIVATED
        ));
    }

    @CommandHandler
    public void handleCommand(CreditAccountCommand command){
        log.info("#################  CreditAccountCommand Command Received");
        if (!status.equals(AccountStatus.ACTIVATED)) throw new RuntimeException("This account can not be debited because of the account is not activated. The current status is "+status);
        if(command.getAmount()<=0) throw new IllegalArgumentException("Amount must be positive");
        AggregateLifecycle.apply(new AccountCreditedEvent(
                command.getId(),
                command.getAmount(),
                command.getCurrency()
        ));
    }

    @CommandHandler
    public void handleCommand(DebitAccountCommand command){
        log.info("#################  DebitAccountCommand Command Received");
        if (!status.equals(AccountStatus.ACTIVATED)) throw new RuntimeException("This account can not be debited because of the account is not activated. The current status is "+status);
        if(balance < command.getAmount()) throw new IllegalArgumentException("Balance not sufficient exception");
        if(command.getAmount()<=0) throw new IllegalArgumentException("Amount must be positive");
        AggregateLifecycle.apply(new AccountDebitedEvent(
                command.getId(),
                command.getAmount(),
                command.getCurrency()
        ));
    }

    @EventSourcingHandler
    public void on(AccountCreatedEvent event){
        log.info("################# AccountCreatedEvent Occured ##############");
        this.accountId=event.getAccountId();
        this.balance=event.getInitialBalance();
        this.currency=event.getCurrency();
        this.status=event.getStatus();
        }

    @EventSourcingHandler
    public void on(AccountCreditedEvent event){
        log.info(" ################## AccountCreditedEvent occured");
        this.accountId =event.getAccountId();
        this.balance = this.balance + event.getAmount();
    }

    @EventSourcingHandler
    public void on(AccountDebitedEvent event){
        log.info(" ################## AccountDebitedEvent occured");
        this.accountId =event.getAccountId();
        this.balance = this.balance + event.getAmount();
    }

    @EventSourcingHandler
    public void on(AccountActivatedEvent event){
        log.info(" ################## AccountActivatedtedEvent occured");
        this.accountId =event.getAccountId();
        this.status = event.getStatus();
    }

    @CommandHandler
    public void handleCommand(UpdateAccountStatusCommand command){
        log.info("#################  UpdateAccountStatusCommand Command Received");
        if (command.getStatus()==status) throw new RuntimeException("this account "+command.getId()+"is already"+command.getStatus());
        AggregateLifecycle.apply(new AccountStatusUpdatedEvent(
                command.getId(),
                command.getStatus()
        ));
    }

    @EventSourcingHandler
    public void on(AccountStatusUpdatedEvent event){
        log.info("#################  AccountStatusUpdatedEvent Occured ##############");
        this.accountId=event.getAccountId();
        this.status=event.getStatus();
    }

}
