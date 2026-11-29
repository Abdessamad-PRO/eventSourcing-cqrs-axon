package com.monprojet.eventsourcingcqrsaxon.commands.dtos;


import com.monprojet.eventsourcingcqrsaxon.enums.AccountStatus;

public record UpdateAccountStatusRequestDTO
 (String accountId, AccountStatus status)
{ }
