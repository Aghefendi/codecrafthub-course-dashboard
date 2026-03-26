package com.codecrafthub.service;

import com.codecrafthub.exception.BadRequestException;
import com.codecrafthub.exception.CourseNotFoundException;
import com.codecrafthub.exception.FileStorageException;
import com.codecrafthub.model.Course;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class CourseService {

    // Allowed workflow values for the status field.
    private static final Set<String> VALID_STATUSES = Set.of("Not Started", "In Progress", "Completed");

    private final ObjectMapper objectMapper;
    private final File storageFile;

    public CourseService(ObjectMapper objectMapper, @Value("${app.storage.file:courses.json}") String storagePath) {
        this.objectMapper = objectMapper;
        this.storageFile = new File(storagePath);
    }

    // Read all courses from JSON for every request.
    public List<Course> getAllCourses() {
        return loadCourses();
    }

    // Find one course by id; throw 404 when it does not exist.
    public Course getCourseById(Long id) {
        return loadCourses().stream()
                .filter(c -> c.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new CourseNotFoundException(id));
    }

    // Create a new course, validate fields, assign id and createdAt, then save.
    public Course createCourse(Course course) {
        validateRequiredFields(course);
        validateStatus(course.getStatus());

        List<Course> courses = loadCourses();
        course.setId(nextId(courses));
        course.setCreatedAt(LocalDateTime.now());
        courses.add(course);
        saveCourses(courses);
        return course;
    }

    // Update an existing course. id and createdAt stay controlled by the server.
    public Course updateCourse(Long id, Course updatedCourse) {
        validateRequiredFields(updatedCourse);
        validateStatus(updatedCourse.getStatus());

        List<Course> courses = loadCourses();
        for (int i = 0; i < courses.size(); i++) {
            Course existing = courses.get(i);
            if (existing.getId().equals(id)) {
                existing.setName(updatedCourse.getName());
                existing.setDescription(updatedCourse.getDescription());
                existing.setTargetDate(updatedCourse.getTargetDate());
                existing.setStatus(updatedCourse.getStatus());
                saveCourses(courses);
                return existing;
            }
        }
        throw new CourseNotFoundException(id);
    }

    // Delete a course by id and return true when deletion happened.
    public boolean deleteCourse(Long id) {
        List<Course> courses = loadCourses();
        boolean removed = courses.removeIf(c -> c.getId().equals(id));
        if (removed) {
            saveCourses(courses);
            return true;
        }
        throw new CourseNotFoundException(id);
    }

    // Loads courses from JSON. If file is missing, it is created automatically.
    private List<Course> loadCourses() {
        try {
            if (storageFile.exists()) {
                return objectMapper.readValue(storageFile, new TypeReference<List<Course>>() {
                });
            } else {
                createStorageFile();
                return new ArrayList<>();
            }
        } catch (IOException e) {
            throw new FileStorageException("Failed to load courses from " + storageFile.getAbsolutePath(), e);
        }
    }

    // Persists the updated in-memory list back into JSON file.
    private void saveCourses(List<Course> courses) {
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, courses);
        } catch (IOException e) {
            throw new FileStorageException("Failed to save courses to " + storageFile.getAbsolutePath(), e);
        }
    }

    // Creates an empty JSON file the first time the app runs.
    private void createStorageFile() throws IOException {
        File parent = storageFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(storageFile, new ArrayList<>());
    }

    // Finds the next id so ids start at 1 and grow by one.
    private Long nextId(List<Course> courses) {
        return courses.stream()
                .map(Course::getId)
                .filter(id -> id != null)
                .max(Long::compareTo)
                .orElse(0L) + 1;
    }

    // Central place for required-field checks to keep controller simple.
    private void validateRequiredFields(Course course) {
        List<String> missingFields = new ArrayList<>();

        if (isBlank(course.getName())) {
            missingFields.add("name");
        }
        if (isBlank(course.getDescription())) {
            missingFields.add("description");
        }
        if (course.getTargetDate() == null) {
            missingFields.add("targetDate");
        }
        if (isBlank(course.getStatus())) {
            missingFields.add("status");
        }

        if (!missingFields.isEmpty()) {
            throw new BadRequestException("Missing required fields: " + String.join(", ", missingFields));
        }
    }

    // Ensures status is one of the allowed values.
    private void validateStatus(String status) {
        if (status == null || !VALID_STATUSES.contains(status)) {
            throw new BadRequestException(
                    "Invalid status value. Allowed values are: " + String.join(", ", VALID_STATUSES));
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
