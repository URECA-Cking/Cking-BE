package kr.co.cking.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.resource.Delay;

@SpringBootTest
class RedisReconnectConfigTest {

    @Autowired
    private LettuceConnectionFactory connectionFactory;

    @Test
    void Redis가_오래_응답하지_않아도_재연결_간격은_1초를_넘지_않는다() {
        ClientResources resources = connectionFactory.getClientConfiguration().getClientResources().orElseThrow();
        Delay delay = resources.reconnectDelay();

        assertThat(delay.createDelay(1)).isLessThanOrEqualTo(Duration.ofSeconds(1));
        assertThat(delay.createDelay(15)).isEqualTo(Duration.ofSeconds(1));
        assertThat(delay.createDelay(30)).isEqualTo(Duration.ofSeconds(1));
    }
}
