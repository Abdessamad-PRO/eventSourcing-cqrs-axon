package com.monprojet.eventsourcingcqrsaxon.commands.dtos;


public record DebitAccountRequestDTO
 (String accountId,double amount , String currency)
{ }
