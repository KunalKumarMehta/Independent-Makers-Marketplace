package edu.sst.independentmakersmarketplace;

import edu.sst.independentmakersmarketplace.controller.ProductController;
import edu.sst.independentmakersmarketplace.exception.InvalidRequestException;
import edu.sst.independentmakersmarketplace.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Errors that a client cannot cause, simulated in the service. Needs no database. */
@WebMvcTest(ProductController.class)
@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTests {

    @Autowired MockMvc mvc;
    @MockitoBean ProductService service;

    @Test
    void unexpectedExceptionIsLoggedButNotShown(CapturedOutput output) throws Exception {
        when(service.findById(1L)).thenThrow(new IllegalStateException("secret cause"));

        mvc.perform(get("/api/listings/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("""
                        {"status":500,"message":"Internal server error","path":"/api/listings/1","errors":{}}
                        """, JsonCompareMode.STRICT));

        assertThat(output).contains("secret cause");
    }

    @Test
    void invalidRequestFoundByAServiceIsABadRequest() throws Exception {
        when(service.findById(1L)).thenThrow(new InvalidRequestException("Not valid"));

        mvc.perform(get("/api/listings/1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"status":400,"message":"Not valid","path":"/api/listings/1","errors":{}}
                        """, JsonCompareMode.STRICT));
    }
}
