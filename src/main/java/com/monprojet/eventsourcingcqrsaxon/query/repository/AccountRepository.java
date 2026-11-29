package com.monprojet.eventsourcingcqrsaxon.query.repository;

import com.monprojet.eventsourcingcqrsaxon.query.entities.Account;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account,String> {
}
