package net.rolibrt.itp_reminder.support;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The application's password encoder, which a test can stop inside {@link #encode}. An admin's save that
 * sets a new password encodes it after it read the user and before it writes: a test can stop the save there
 * and change the user in the database meanwhile. Without a {@link #hold}, the encoder only passes the calls on.
 */
public class HoldablePasswordEncoder extends BCryptPasswordEncoder {

    private static final long WAIT_SECONDS = 60;

    private final BCryptPasswordEncoder encoder;
    private final AtomicReference<Hold> hold = new AtomicReference<>();

    public HoldablePasswordEncoder(BCryptPasswordEncoder encoder) {
        this.encoder = encoder;
    }

    /** Puts the application's encoder into a {@link HoldablePasswordEncoder}, so all tests share one context. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {
        @Bean
        static BeanPostProcessor holdablePasswordEncoder() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof BCryptPasswordEncoder encoder && !(bean instanceof HoldablePasswordEncoder)) {
                        return new HoldablePasswordEncoder(encoder);
                    }
                    return bean;
                }
            };
        }
    }

    /** The next encode of this password stops until {@link Hold#release()}. */
    public Hold hold(String rawPassword) {
        Hold next = new Hold(rawPassword);
        if (!hold.compareAndSet(null, next)) {
            throw new IllegalStateException("A hold is set already");
        }
        return next;
    }

    @Override
    public String encode(CharSequence rawPassword) {
        Hold current = hold.get();
        if (current != null && current.rawPassword.contentEquals(rawPassword) && hold.compareAndSet(current, null)) {
            current.reached.countDown();
            try {
                if (!current.released.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The test did not release the held encode");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return encoder.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        return encoder.matches(rawPassword, encodedPassword);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return encoder.upgradeEncoding(encodedPassword);
    }

    /** One stop of {@link #encode}. Closing it releases the encode and removes the hold if no encode came. */
    public final class Hold implements AutoCloseable {
        private final String rawPassword;
        private final CountDownLatch reached = new CountDownLatch(1);
        private final CountDownLatch released = new CountDownLatch(1);

        private Hold(String rawPassword) {
            this.rawPassword = rawPassword;
        }

        /** Waits until a request stops in encode. */
        public void awaitReached() throws InterruptedException {
            if (!reached.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("No request encoded the held password");
            }
        }

        /** Lets the stopped encode go on. */
        public void release() {
            released.countDown();
        }

        @Override
        public void close() {
            hold.compareAndSet(this, null);
            release();
        }
    }
}
