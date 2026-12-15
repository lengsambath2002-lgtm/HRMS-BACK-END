package com.lsb.hrms.employee.service;

import com.lsb.hrms.common.tenant.CurrentCompany;

import com.lsb.hrms.employee.model.Contract;
import com.lsb.hrms.employee.repository.ContractRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ContractService {
    private final ContractRepository contractRepository;
    private final CurrentCompany currentCompany;

    public List<Contract> getAllContracts() {
        return contractRepository.findByOrgIdOrderByIdAsc(currentCompany.id());
    }
}

