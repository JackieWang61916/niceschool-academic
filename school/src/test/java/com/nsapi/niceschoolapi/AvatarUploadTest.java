package com.nsapi.niceschoolapi;

import com.nsapi.niceschoolapi.common.config.MyWebMvcConfigurer;
import com.nsapi.niceschoolapi.service.UploadService;
import com.nsapi.niceschoolapi.service.impl.UploadServiceImpl;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader;
import org.springframework.mock.env.MockPropertySource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class AvatarUploadTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private GenericWebApplicationContext context;
    private UploadService uploads;
    private Path directory;
    private Path legacyDirectory;
    private URLClassLoader classLoader;
    private ResourceHttpRequestHandler handler;

    @Before
    public void setUp() throws Exception {
        directory = temp.getRoot().toPath().resolve("avatar files");
        Path resources = temp.newFolder("classpath").toPath();
        legacyDirectory = Files.createDirectories(resources.resolve("static/upload"));
        classLoader = new URLClassLoader(new URL[]{resources.toUri().toURL()}, getClass().getClassLoader());
        context = new GenericWebApplicationContext(new MockServletContext());
        context.setClassLoader(classLoader);
        context.getEnvironment().getPropertySources().addFirst(new MockPropertySource()
                .withProperty("school.upload.avatar-dir", directory.toString()));
        new AnnotatedBeanDefinitionReader(context).register(MyWebMvcConfigurer.class, UploadServiceImpl.class);
        context.refresh();
        uploads = context.getBean(UploadService.class);
        class Registry extends ResourceHandlerRegistry {
            Registry() { super(context, context.getServletContext()); }
            ResourceHttpRequestHandler avatarHandler() {
                SimpleUrlHandlerMapping mapping = (SimpleUrlHandlerMapping) getHandlerMapping();
                return (ResourceHttpRequestHandler) mapping.getUrlMap().get("/static/upload/**");
            }
        }
        Registry registry = new Registry();
        context.getBean(MyWebMvcConfigurer.class).addResourceHandlers(registry);
        handler = registry.avatarHandler();
    }

    @After
    public void tearDown() throws Exception {
        if (context != null) context.close();
        if (classLoader != null) classLoader.close();
    }

    @Test
    public void uploadAndReadFromExternalDirectory() throws Exception {
        for (String format : new String[]{"png", "jpeg"}) {
            byte[] data = picture(format, 3, 2);
            MockMultipartFile file = new MockMultipartFile("icon", "用户头像." + format, "image/" + format, data);
            String url = uploads.upload(file);
            assertTrue(url.matches("/static/upload/[a-f0-9]{64}\\.(png|jpg)"));
            assertEquals(url, uploads.upload(file));
            String name = url.substring("/static/upload/".length());
            Path saved = directory.resolve(name);
            assertEquals(3, ImageIO.read(saved.toFile()).getWidth());
            MockHttpServletResponse response = read(name);
            assertEquals(200, response.getStatus());
            assertArrayEquals(Files.readAllBytes(saved), response.getContentAsByteArray());
        }
    }

    @Test
    public void readsPreviouslyStoredAvatarFromClasspath() throws Exception {
        String legacyName = "d43074ea-755d-4e5f-b595-361c78af4915.GIF";
        byte[] gif = picture("gif", 2, 1);
        Files.write(legacyDirectory.resolve(legacyName), gif);
        MockHttpServletResponse response = read(legacyName);
        assertEquals(200, response.getStatus());
        assertArrayEquals(gif, response.getContentAsByteArray());
        Files.write(legacyDirectory.resolve("notes.txt"), new byte[]{1});
        var missing = org.junit.Assert.assertThrows(
                org.springframework.web.servlet.resource.NoResourceFoundException.class, () -> read("notes.txt"));
        assertEquals(404, missing.getStatusCode().value());
    }

    @Test
    public void rejectsInvalidImagesBeforeWriting() throws Exception {
        byte[] png = picture("png", 2, 2);
        reject("face.png", "image/png", new byte[0]);
        reject("face.txt", "text/plain", png);
        reject("album/face.png", "image/png", png);
        reject("face.png", "text/plain", png);
        reject("face.jpg", "image/jpeg", png);
        reject("face.png", "image/png", new byte[]{1, 2, 3});
        reject("face.png", "image/png", new byte[1024 * 1024 + 1]);
        reject("face.png", "image/png", picture("png", 4097, 1));
        assertFalse(Files.exists(directory));
    }

    private void reject(String name, String type, byte[] data) throws Exception {
        try {
            uploads.upload(new MockMultipartFile("icon", name, type, data));
            fail("Unexpectedly accepted " + name);
        } catch (IllegalArgumentException expected) {
            assertFalse(expected.getMessage().isEmpty());
        }
    }

    private MockHttpServletResponse read(String name) throws Exception {
        assertNotNull("avatar resource handler", handler);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/static/upload/" + name);
        request.setAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE, name);
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.handleRequest(request, response);
        return response;
    }

    private byte[] picture(String format, int width, int height) throws Exception {
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, stream));
        return stream.toByteArray();
    }
}
