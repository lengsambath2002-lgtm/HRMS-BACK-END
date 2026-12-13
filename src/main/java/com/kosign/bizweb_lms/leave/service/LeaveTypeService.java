package com.kosign.bizweb_lms.leave.service;

import com.kosign.bizweb_lms.leave.dto.LeaveTypeRequestDto;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.leave.repository.LeaveTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;


import java.util.List;

@Service
@RequiredArgsConstructor
public class LeaveTypeService {
    private final LeaveTypeRepository leaveTypeRepository;
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;
    private final com.kosign.bizweb_lms.common.tenant.CompanySettings companySettings;


    public LeaveType createLeaveType(LeaveTypeRequestDto leaveTypeRequestDto){
        LeaveType leaveType= new LeaveType();
        if (leaveTypeRequestDto.getId()==null || leaveTypeRequestDto.getId().isEmpty() || leaveTypeRequestDto.getId().isBlank()){
            throw new NullPointerException("LeaveType id can not be null or blank");
        }else {
            leaveType.setId(leaveTypeRequestDto.getId());
        }
        if (leaveTypeRequestDto.getName()==null || leaveTypeRequestDto.getName().isBlank() || leaveTypeRequestDto.getName().isEmpty()){
            throw new NullPointerException("Leave Name can not be null or blank");
        }else {
            leaveType.setName(leaveTypeRequestDto.getName());
        }
        if (leaveTypeRequestDto.getDescription()==null || leaveTypeRequestDto.getDescription().isBlank() || leaveTypeRequestDto.getDescription().isEmpty()){
            throw new NullPointerException("Leave Description can not be null or blank");
        }else {
            leaveType.setDescription(leaveTypeRequestDto.getDescription());
        }

        return leaveTypeRepository.save(leaveType);
    }

    public LeaveType getLeaveType(String id) {
        return leaveTypeRepository.findById(id).orElse(null);
    }

    /** Leave types the signed-in user's company offers, with the company's days. */
    public List<LeaveType> listLeaveType() {
        return companySettings.leaveTypesWithCompanyDays(currentCompany.id());
    }
}
