package com.bluemoon.seed;

import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Person;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Seeder tài khoản demo cho 3 role BQT, NV, RESIDENT (F01 - W1-04).
 * Tên đăng nhập trùng database/seed/demo_seed.sql: khi đã chạy seed SQL thì seeder này bỏ qua, không tạo thêm tài khoản.
 * Chỉ liên kết với các Person đã tồn tại trong CSDL, tuyệt đối không tự tạo Person.
 */
@Component
@Order(2)
public class AccountDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountDataSeeder.class);

    private final AccountRepository accountRepository;
    private final PersonRepository personRepository;
    private final AccountService accountService;

    public AccountDataSeeder(AccountRepository accountRepository,
                             PersonRepository personRepository,
                             AccountService accountService) {
        this.accountRepository = accountRepository;
        this.personRepository = personRepository;
        this.accountService = accountService;
    }

    @Override
    public void run(String... args) {
        try {
            seedDemoAccounts();
        } catch (Exception ex) {
            log.warn("Bỏ qua seed tài khoản demo do chưa kết nối được CSDL hoặc lỗi khởi tạo: {}", ex.getMessage());
        }
    }

    public void seedDemoAccounts() {
        List<DemoAccountSpec> demoSpecs = List.of(
                new DemoAccountSpec("bqt.khanh", "bluemoon26", AccountRole.BQT),
                new DemoAccountSpec("nv.thuha", "bluemoon26", AccountRole.NV),
                new DemoAccountSpec("cudan.hoang", "bluemoon26", AccountRole.RESIDENT)
        );

        List<Person> availablePersons = new ArrayList<>();
        for (Person person : personRepository.findAll()) {
            if (!accountRepository.existsByPerson_PersonId(person.getPersonId())) {
                availablePersons.add(person);
            }
        }

        int personIndex = 0;
        for (DemoAccountSpec spec : demoSpecs) {
            if (accountRepository.existsByUsername(spec.username())) {
                continue;
            }

            if (personIndex >= availablePersons.size()) {
                log.warn("Không có Person sẵn có chưa gán tài khoản để seed cho '{}'. F01 không tự tạo Person.", spec.username());
                continue;
            }

            Person targetPerson = availablePersons.get(personIndex);
            personIndex++;

            accountService.createAccount(
                    targetPerson.getPersonId(),
                    spec.username(),
                    spec.rawPassword(),
                    spec.role(),
                    null
            );
            log.info("Đã seed tài khoản demo '{}' (role={}) liên kết với personId={}.",
                    spec.username(), spec.role(), targetPerson.getPersonId());
        }
    }

    private record DemoAccountSpec(String username, String rawPassword, AccountRole role) {}
}
