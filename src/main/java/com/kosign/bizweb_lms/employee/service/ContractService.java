package com.kosign.bizweb_lms.employee.service;

import com.kosign.bizweb_lms.common.tenant.CurrentCompany;

import com.kosign.bizweb_lms.employee.model.Contract;
import com.kosign.bizweb_lms.employee.repository.ContractRepository;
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

