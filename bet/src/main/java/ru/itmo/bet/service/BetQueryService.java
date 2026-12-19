package ru.itmo.bet.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.itmo.bet.entity.Account;
import ru.itmo.bet.repository.AccountRepository;
import ru.itmo.bet.repository.BetQueryRepository;

@Service
public class BetQueryService {
    private final BetQueryRepository queries;
    private final AccountRepository accounts;

    public BetQueryService(BetQueryRepository queries, AccountRepository accounts) {
        this.queries = queries;
        this.accounts = accounts;
    }

    public List<Map<String, Object>> events(Integer course, String status, String search) {
        return queries.events(course, status, search);
    }

    public Map<String, Object> event(int id) {
        var event = queries.event(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Прогноз не найден."));
        var result = new HashMap<>(event);
        result.put("market", queries.market(id));
        return result;
    }

    public Account account(String login) {
        return accounts.findByLogin(login).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Аккаунт не найден."));
    }

    public List<Map<String, Object>> stakes(String login, Boolean active) {
        return queries.stakes(account(login).getId(), active);
    }

    public List<Map<String, Object>> operations(String login) {
        return queries.operations(account(login).getId());
    }

    public List<Map<String, Object>> notifications(String login) {
        return queries.notifications(account(login).getId());
    }

    @Transactional
    public void markRead(String login, int id) {
        if (queries.markRead(account(login).getId(), id) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Уведомление не найдено.");
        }
    }

    public Map<String, Object> statistics(String login) {
        return queries.statistics(account(login).getId());
    }

    public List<Map<String, Object>> accounts() {
        return queries.accounts();
    }

    public List<Map<String, Object>> accountStakes(int id) {
        if (!accounts.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Аккаунт не найден.");
        }
        return queries.stakes(id, null);
    }
}
