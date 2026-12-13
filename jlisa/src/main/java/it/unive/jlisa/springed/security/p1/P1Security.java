package it.unive.jlisa.springed.security.p1;

import it.unive.jlisa.springed.security.p1.accesspolicy.AccessPolicy;
import it.unive.lisa.program.Unit;

public interface P1Security {

	AccessPolicy p1(
			Unit[] p);
}
