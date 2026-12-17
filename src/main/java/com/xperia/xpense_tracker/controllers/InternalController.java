package com.xperia.xpense_tracker.controllers;

import com.xperia.xpense_tracker.models.entities.tracker.Expenses;
import com.xperia.xpense_tracker.models.response.AbstractResponse;
import com.xperia.xpense_tracker.models.response.ErrorResponse;
import com.xperia.xpense_tracker.models.response.SuccessResponse;
import com.xperia.xpense_tracker.services.InternalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.xperia.exception.TrackerNotFoundException;
import org.xperia.models.SharedExpenseModel;
import org.xperia.models.SharedMailDetails;
import org.xperia.models.SharedOauthTokenModel;
import org.xperia.models.SharedUserSetting;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;


@RestController
@RequestMapping("/api/internal")
public class InternalController {

    private static final Logger LOGGER = LoggerFactory.getLogger(InternalController.class);

    private final InternalService internalService;

    @Autowired
    public InternalController(InternalService internalService){
        this.internalService = internalService;
    }

    @GetMapping(value = "/users/google", produces = "application/json")
    public ResponseEntity<AbstractResponse> fetchGoogleDetailsOfUsers(){
        List<SharedOauthTokenModel> validTokens = this.internalService.findUsersWithGoogleAccessToken();
        return ResponseEntity.ok().body(new SuccessResponse(validTokens));
    }

    @GetMapping(value = "/users/{userId}/google")
    public ResponseEntity<AbstractResponse> findGoogleDetailsOfUser(@PathVariable("userId") String userId){
        SharedOauthTokenModel validToken = this.internalService.findGoogleUser(userId);
        return ResponseEntity.ok().body(new SuccessResponse(validToken));
    }

    @GetMapping("/user/settings")
    public ResponseEntity<AbstractResponse> fetchUserSettings(@RequestParam("email") String email,
                                                              @RequestParam("settingsType") String type){

        try{
            email = URLDecoder.decode(email, StandardCharsets.UTF_8);
            SharedUserSetting userSettings = this.internalService.findUserSettingsByType(email, type);
            return ResponseEntity.ok(new SuccessResponse(userSettings));
        }catch (Exception ex){
            LOGGER.error("Error fetching settings for user {}", ex.getMessage());
            return ResponseEntity.internalServerError().body(new ErrorResponse(ex.getMessage()));
        }
    }

    @GetMapping("/user/mailDetails")
    public ResponseEntity<AbstractResponse> fetchMailDetails(@RequestParam("email") String email){

        try{
            email = URLDecoder.decode(email, StandardCharsets.UTF_8);
            SharedMailDetails mailDetails = this.internalService.findUserMailDetails(email);
            return ResponseEntity.ok(new SuccessResponse(mailDetails));
        }catch (Exception ex){
            LOGGER.error("Error fetching user mail details for user : {}", email, ex);
            return ResponseEntity.internalServerError().body(new ErrorResponse("Error fetching user mail details"));
        }
    }

    @PostMapping(value = "/refresh/token", produces = "application/json")
    public ResponseEntity<AbstractResponse> refreshAccessToken(@RequestParam(value = "email", required = false) String email){
        try{
            email = URLDecoder.decode(email, StandardCharsets.UTF_8);
            SharedOauthTokenModel refreshedToken = this.internalService.refreshOAuthToken(email);
            return ResponseEntity.ok().body(new SuccessResponse(refreshedToken));
        }catch (TrackerNotFoundException ex){
            return ResponseEntity.notFound().build();
        }
    }


    @PostMapping(value = "/expense", produces = "application/json")
    public ResponseEntity<AbstractResponse> saveExpense(@RequestBody SharedExpenseModel expenseModel){
        try{
            List<Expenses> expenses = internalService.saveExpense(expenseModel);
            return ResponseEntity.ok().body(new SuccessResponse(expenses));
        }catch (Exception ex){
            LOGGER.error("Unable to save expenses for the user : {}", expenseModel.getUserId(), ex);
            return ResponseEntity.internalServerError().body(new ErrorResponse("Unable to save expense"));
        }
    }
}
