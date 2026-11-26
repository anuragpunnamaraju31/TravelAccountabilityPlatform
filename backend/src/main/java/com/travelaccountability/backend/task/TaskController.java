package com.travelaccountability.backend.task;

import com.travelaccountability.backend.task.TaskDtos.CreateDependencyRequest;
import com.travelaccountability.backend.task.TaskDtos.CreateTaskRequest;
import com.travelaccountability.backend.task.TaskDtos.DependencyResponse;
import com.travelaccountability.backend.task.TaskDtos.TaskListResponse;
import com.travelaccountability.backend.task.TaskDtos.TaskResponse;
import com.travelaccountability.backend.task.TaskDtos.UpdateTaskRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/tasks")
public class TaskController {

	private final TaskService service;

	public TaskController(TaskService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public TaskResponse create(@PathVariable long tripId, @Valid @RequestBody CreateTaskRequest request) {
		return service.create(tripId, request);
	}

	@GetMapping
	public TaskListResponse list(@PathVariable long tripId) {
		return service.list(tripId);
	}

	@PatchMapping("/{taskId}")
	public TaskResponse update(@PathVariable long tripId, @PathVariable long taskId,
			@Valid @RequestBody UpdateTaskRequest request) {
		return service.update(tripId, taskId, request);
	}

	@DeleteMapping("/{taskId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable long tripId, @PathVariable long taskId) {
		service.delete(tripId, taskId);
	}

	@PostMapping("/dependencies")
	@ResponseStatus(HttpStatus.CREATED)
	public DependencyResponse addDependency(@PathVariable long tripId,
			@Valid @RequestBody CreateDependencyRequest request) {
		return service.addDependency(tripId, request);
	}

	@DeleteMapping("/dependencies/{dependencyId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void removeDependency(@PathVariable long tripId, @PathVariable long dependencyId) {
		service.removeDependency(tripId, dependencyId);
	}
}
