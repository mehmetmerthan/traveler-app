package com.gezgin.moderation;

import com.gezgin.common.error.NotImplementedException;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

/** Contract stub of {@code sendFeedback} (BR-20.5). Replaced by P2-05. */
@Controller
class FeedbackController {

    @MutationMapping
    Object sendFeedback(@Argument Object input) {
        throw new NotImplementedException("sendFeedback");
    }
}
