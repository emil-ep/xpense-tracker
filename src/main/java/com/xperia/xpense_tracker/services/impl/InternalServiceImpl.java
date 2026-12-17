package com.xperia.xpense_tracker.services.impl;


import com.xperia.xpense_tracker.models.entities.tracker.*;
import com.xperia.xpense_tracker.models.settings.SettingsType;
import com.xperia.xpense_tracker.services.InternalService;
import com.xperia.xpense_tracker.services.Oauth2TokenService;
import com.xperia.xpense_tracker.services.MailDetailsService;
import com.xperia.xpense_tracker.services.ExpenseService;
import com.xperia.xpense_tracker.services.UserSettingsService;
import com.xperia.xpense_tracker.services.UserBankAccountService;
import com.xperia.xpense_tracker.services.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.xperia.exception.TrackerBadRequestException;
import org.xperia.exception.TrackerNotFoundException;
import org.xperia.models.SharedExpenseModel;
import org.xperia.models.SharedMailDetails;
import org.xperia.models.SharedOauthTokenModel;
import org.xperia.models.SharedUserSetting;


import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
public class InternalServiceImpl implements InternalService {

    private static final Logger LOGGER = LoggerFactory.getLogger(InternalServiceImpl.class);

    private final Oauth2TokenService tokenService;

    private final UserSettingsService userSettingsService;

    private final UserService userService;

    private final MailDetailsService mailDetailsService;

    private final ExpenseService expenseService;

    private final UserBankAccountService userBankAccountService;

    @Autowired
    public InternalServiceImpl(Oauth2TokenService tokenService,
                               UserSettingsService userSettingsService,
                               UserService userService,
                               MailDetailsService mailDetailsService,
                               ExpenseService expenseService,
                               UserBankAccountService userBankAccountService){
        this.tokenService = tokenService;
        this.userSettingsService = userSettingsService;
        this.userService = userService;
        this.mailDetailsService = mailDetailsService;
        this.expenseService = expenseService;
        this.userBankAccountService = userBankAccountService;
    }

    @Override
    public List<SharedOauthTokenModel> findUsersWithGoogleAccessToken() {
        return this.tokenService.findAllValidTokens();
    }

    @Override
    public SharedOauthTokenModel findGoogleUser(String userId) {
        Optional<SharedOauthTokenModel> token =  this.tokenService.getTokenByUserId(userId);
        return token.orElse(null);
    }

    @Override
    public SharedOauthTokenModel refreshOAuthToken(String email) throws TrackerNotFoundException{
        Optional<Oauth2Token> userToken = this.tokenService.getTokenByEmail(email);
        if (userToken.isEmpty()){
            LOGGER.error("No auth token found for user : {}", email);
            throw new TrackerNotFoundException("No Auth token found for the user " + email);
        }
        Oauth2Token refreshedToken = this.tokenService.refreshAndSaveToken(userToken.get());
        return new SharedOauthTokenModel(
                refreshedToken.getId(),
                refreshedToken.getAccessToken(),
                refreshedToken.getRefreshToken(),
                refreshedToken.getExpireTimestamp(),
                refreshedToken.getUser().getId(),
                refreshedToken.getUser().getEmail());
    }

    @Override
    public SharedUserSetting findUserSettingsByType(String userEmail, String type) {

        Optional<TrackerUser> user = userService.findUserByEmail(userEmail);
        if (user.isEmpty()){
            throw new TrackerBadRequestException("User not found with the email " + userEmail);
        }
        UserSettings userSettings = userSettingsService.findUserSettingsByType(SettingsType.findByType(type), userEmail);
        return new SharedUserSetting(
                userSettings.getId(),
                userSettings.getType().getType(),
                userSettings.getUser().getEmail(),
                userSettings.getUser().getId(),
                userSettings.getPayload());
    }

    @Override
    public SharedMailDetails findUserMailDetails(String userEmail) {
        Optional<TrackerUser> user = userService.findUserByEmail(userEmail);
        if (user.isEmpty()){
            throw new TrackerBadRequestException("User not found with the email " + userEmail);
        }
        Optional<MailDetails> mailDetails = this.mailDetailsService.findMailDetailsByUserId(user.get().getId());
        if (mailDetails.isPresent()){
            MailDetails userMailDetail = mailDetails.get();
            return new SharedMailDetails(
                    userMailDetail.getHistoryId(),
                    userMailDetail.getLastSynced(),
                    userMailDetail.getUser().getId(),
                    userMailDetail.getUser().getEmail());
        }
        LOGGER.error("mail details not found for user : {}", userEmail);
        throw new TrackerNotFoundException("mail details not found for user " + userEmail);
    }

    @Override
    public List<Expenses> saveExpense(SharedExpenseModel expenseModel) {
        String userId = expenseModel.getUserId();
        Optional<TrackerUser> user = userService.findUserByUserId(userId);

        if (user.isEmpty()){
            LOGGER.error("User with id : {} not found in Xpense tracker while saving live expense ", userId);
            throw new TrackerBadRequestException("User with id " + userId + " not found in Xpense tracker");
        }
        Optional<List<UserBankAccount>> bankAccounts = userBankAccountService
                .findBankAccountByLast4Digits(expenseModel.getLast4BankAccountNo(), user.get());
        if (bankAccounts.isEmpty() || bankAccounts.get().size() > 1){
            LOGGER.error("BankAccount returned is empty or multiple bank account exists with same last 4 digits : {} , " +
                    "userId : {}", expenseModel.getLast4BankAccountNo(), userId);
            throw new TrackerBadRequestException("Bank Account mismatch for the user " + userId);
        }
        Expenses expenses = new Expenses.ExpenseBuilder(user.get(), bankAccounts.get().getFirst(), true)
                .withDescription(expenseModel.getDescription())
                .setDebit(expenseModel.getDebit())
                .setCredit(expenseModel.getCredit())
                .onDate(LocalDate.parse(String.valueOf(expenseModel.getTransactionDate()), DateTimeFormatter.ofPattern("yyyy-MM-dd")))
                .withBankReferenceNo(expenseModel.getBankReferenceNo())
                .build();
        return expenseService.saveExpenses(Collections.singletonList(expenses));
    }
}
