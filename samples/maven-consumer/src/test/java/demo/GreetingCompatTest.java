package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.winplaybox.jsoncompat.JsonCompat;
import io.github.winplaybox.jsoncompat.jackson.JacksonCodec;
import org.junit.jupiter.api.Test;

class GreetingCompatTest {
    record Greeting(String text, int count) {}

    static final JacksonCodec<Greeting> CODEC = JacksonCodec.of(new ObjectMapper(), Greeting.class);

    @Test
    void backwardReadable() {
        JsonCompat.assertBackwardReadable("greeting", CODEC);
    }

    @Test
    void stableEncoding() {
        JsonCompat.assertStableEncoding("greeting", new Greeting("hi", 2), CODEC);
    }
}
