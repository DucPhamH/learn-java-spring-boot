package com.example.stock.stock;

import com.example.stock.auth.AccessTokenDenylist;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.stock.config.JwtConfig;
import com.example.stock.config.SecurityConfig;
import com.example.stock.config.SecurityProblemHandler;
import com.example.stock.stock.dto.StockResponse;
import com.example.stock.stock.exception.DuplicateStockException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * SLICE TEST tầng web: chỉ bật StockController + filter bảo mật + GlobalExceptionHandler + validation.
 * KHÔNG bật service thật, KHÔNG DB, KHÔNG Docker.
 */
@WebMvcTest(StockController.class)
@Import({SecurityConfig.class, JwtConfig.class, SecurityProblemHandler.class})  // slice không tự quét cấu hình của bạn
class StockControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean StockService stockService;      // đặt MOCK vào vị trí bean StockService trong Spring
    @MockitoBean AccessTokenDenylist accessTokenDenylist;   // Tuần 7: JwtDecoder cần bảng đen (Redis) → test web giả lập nó

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Test
    void create_invalidBody_returns400WithFieldErrors_andNeverCallsService() throws Exception {
        mvc.perform(post("/api/stocks").with(asAdmin()).contentType(JSON).content("{\"symbol\":\"hp\",\"price\":-1}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors.symbol").exists())
           .andExpect(jsonPath("$.errors.price").value("Giá phải lớn hơn 0"));
        verify(stockService, never()).create(anyString(), anyLong());   // dữ liệu sai thì không tới service
    }

    @Test
    void create_duplicate_returns409() throws Exception {
        when(stockService.create("FPT", 1000)).thenThrow(new DuplicateStockException("FPT"));

        mvc.perform(post("/api/stocks").with(asAdmin()).contentType(JSON).content("{\"symbol\":\"FPT\",\"price\":1000}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.detail").value("Mã FPT đã tồn tại"));
    }

    @Test
    void create_valid_returns201() throws Exception {
        when(stockService.create("HPG", 25000)).thenReturn(new StockResponse("HPG", 25000));

        mvc.perform(post("/api/stocks").with(asAdmin()).contentType(JSON).content("{\"symbol\":\"HPG\",\"price\":25000}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.symbol").value("HPG"));
    }

    @Test
    void create_asNormalUser_returns403() throws Exception {
        mvc.perform(post("/api/stocks").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                .contentType(JSON).content("{\"symbol\":\"HPG\",\"price\":25000}"))
           .andExpect(status().isForbidden());
        verify(stockService, never()).create(any(), anyLong());
    }

    private static JwtRequestPostProcessor asAdmin() {
        return jwt().jwt(j -> j.subject("admin")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
