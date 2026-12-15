package com.lsb.hrms.schedule.service;

import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.schedule.model.WorkHourSet;
import com.lsb.hrms.schedule.repository.WorkHourSetRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class WorkHourSetService {
    private final WorkHourSetRepository workHourSetRepository;
    private final CurrentCompany currentCompany;

    public List<WorkHourSet> listAllWorkHour() {
        return workHourSetRepository.findAllWithHourSets(currentCompany.id());
    }
}
