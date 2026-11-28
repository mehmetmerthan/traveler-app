package com.gezgin.moderation;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.identity.Payloads.SuccessPayload;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

/** Resolver of {@code sendFeedback} (BR-20.5). Needs a signed-in user. */
@Controller
class FeedbackController {

    /** {@code SendFeedbackInput}; the lengths are checked, after trimming, by {@link FeedbackService}. */
    record SendFeedbackInput(String text, String appVersion) {}

    private final FeedbackService feedback;

    FeedbackController(FeedbackService feedback) {
        this.feedback = feedback;
    }

    @MutationMapping
    SuccessPayload sendFeedback(@Argument SendFeedbackInput input) {
        feedback.send(CurrentUser.require().userId(), input.text(), input.appVersion());
        return new SuccessPayload(true);
    }
}
