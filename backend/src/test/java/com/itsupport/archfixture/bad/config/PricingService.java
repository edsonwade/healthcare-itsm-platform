package com.itsupport.archfixture.bad.config;

import org.springframework.stereotype.Service;

/**
 * Architecture fixture (ArchitectureRulesTest), violation: a business service in config. Outside
 * com.itsupport.commandcenter, so component scanning never registers it.
 */
@Service
public class PricingService {
}
