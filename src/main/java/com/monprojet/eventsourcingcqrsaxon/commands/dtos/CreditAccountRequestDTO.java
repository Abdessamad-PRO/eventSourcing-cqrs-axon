package com.monprojet.eventsourcingcqrsaxon.commands.dtos;


public record CreditAccountRequestDTO
 (String accountId,double amount , String currency)
{ }
