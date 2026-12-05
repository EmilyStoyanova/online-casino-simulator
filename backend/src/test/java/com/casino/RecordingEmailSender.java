package com.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.casino.common.email.service.DeliveryResult;
import com.casino.common.email.service.EmailMessage;
import com.casino.common.email.service.EmailSender;

/**
 * The email sender of every test application context ({@link TestEmailContextCustomizerFactory}): records
 * the messages in memory and never contacts a provider. Tests can choose the result of each send.
 */
public class RecordingEmailSender implements EmailSender {

    private static final Pattern TOKEN = Pattern.compile("#token=([A-Za-z0-9_-]{43})");

    private final List<EmailMessage> messages = new ArrayList<>();
    private Function<EmailMessage, DeliveryResult> responder = message -> new DeliveryResult.Sent("test-" + message.tag());
    private int attempts;

    @Override
    public synchronized DeliveryResult send(EmailMessage message) {
        attempts++;
        DeliveryResult result = responder.apply(message);
        if (result instanceof DeliveryResult.Sent || result instanceof DeliveryResult.Uncertain) {
            // An uncertain send may have been delivered: the recipient may have the message.
            messages.add(message);
        }
        return result;
    }

    /** Delivered (or possibly delivered) messages, oldest first. */
    public synchronized List<EmailMessage> messages() {
        return List.copyOf(messages);
    }

    public synchronized List<EmailMessage> messagesTo(String address) {
        return messages.stream().filter(message -> message.to().equals(address)).toList();
    }

    /** Every call of {@link #send}, including the ones that were not delivered. */
    public synchronized int attempts() {
        return attempts;
    }

    /** The token of the newest link sent to {@code address}. */
    public synchronized Optional<String> latestToken(String address) {
        List<EmailMessage> sent = messagesTo(address);
        for (int i = sent.size() - 1; i >= 0; i--) {
            Matcher matcher = TOKEN.matcher(sent.get(i).textContent());
            if (matcher.find()) {
                return Optional.of(matcher.group(1));
            }
        }
        return Optional.empty();
    }

    public synchronized void respondWith(Function<EmailMessage, DeliveryResult> responder) {
        this.responder = responder;
    }

    /** Forgets the messages and sends successfully again. */
    public synchronized void reset() {
        messages.clear();
        attempts = 0;
        responder = message -> new DeliveryResult.Sent("test-" + message.tag());
    }
}
