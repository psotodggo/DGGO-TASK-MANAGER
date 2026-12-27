package com.example.data

data class SeedAppointment(
    val id: String,
    val name: String,
    val abbreviation: String,
    val category: AppointmentCategory,
    val sortOrder: Long
)

data class SeedKra(
    val id: String,
    val kraNumber: Long,
    val code: String,
    val title: String,
    val focusDescription: String
)

data class SeedTask(
    val taskNumber: Int,
    val kraId: String,
    val description: String,
    val assignedIds: List<String>,
    val remarks: String = ""
) {
    val taskId: String get() = "TSK-$taskNumber"
    val shortTitle: String
        get() = if (description.length <= 72) description
        else description.take(69).trimEnd() + "..."
}

object OfficialKraSeedData {

    const val BOOTSTRAP_PSO_EMAIL = "psotodggo@gmail.com"

    val appointments: List<SeedAppointment> = listOf(
        SeedAppointment("DGGO", "Director General Ground Operations", "DGGO", AppointmentCategory.SENIOR_MGMT, 1),
        SeedAppointment("DGO_PP", "Director Ground Operations Personnel and Planning", "DGO P&P", AppointmentCategory.SENIOR_MGMT, 2),
        SeedAppointment("DFP", "Director Force Protection", "DFP", AppointmentCategory.SENIOR_MGMT, 3),
        SeedAppointment("DSO", "Director Special Operations", "DSO", AppointmentCategory.SENIOR_MGMT, 4),
        SeedAppointment("SOGO_1", "Staff Officer Ground Operations 1", "SOGO 1", AppointmentCategory.STAFF_OFFICERS, 5),
        SeedAppointment("SOGO_2", "Staff Officer Ground Operations 2", "SOGO 2", AppointmentCategory.STAFF_OFFICERS, 6),
        SeedAppointment("SOGO_3", "Staff Officer Ground Operations 3", "SOGO 3", AppointmentCategory.STAFF_OFFICERS, 7),
        SeedAppointment("SOGO_4", "Staff Officer Ground Operations 4", "SOGO 4", AppointmentCategory.STAFF_OFFICERS, 8),
        SeedAppointment("SOGO_5", "Staff Officer Ground Operations 5", "SOGO 5", AppointmentCategory.STAFF_OFFICERS, 9),
        SeedAppointment("SOGO_6", "Staff Officer Ground Operations 6", "SOGO 6", AppointmentCategory.STAFF_OFFICERS, 10),
        SeedAppointment("SOGO_7", "Staff Officer Ground Operations 7", "SOGO 7", AppointmentCategory.STAFF_OFFICERS, 11),
        SeedAppointment("SOGO_8", "Staff Officer Ground Operations 8", "SOGO 8", AppointmentCategory.STAFF_OFFICERS, 12),
        SeedAppointment("REC_CO_DOFGO", "Recruiting Coordinating Officer Directorate of Ground Operations", "Rec Co DofGO", AppointmentCategory.RECRUITING, 13),
        SeedAppointment("PSO", "Personal Staff Officer", "PSO", AppointmentCategory.PERSONAL_STAFF, 14)
    )

    private val allStaffOfficers = listOf("SOGO_1", "SOGO_2", "SOGO_3", "SOGO_4", "SOGO_5", "SOGO_6", "SOGO_7", "SOGO_8")
    private val allDirectorsAndSOs = listOf("DGO_PP", "DFP", "DSO") + allStaffOfficers

    val kras: List<SeedKra> = listOf(
        SeedKra(
            "kra_1", 1, "KRA 1",
            "Force Structure, Manpower & Career Management",
            "Organizational structure, manpower planning, career progression, recruitment, posting and personnel employment."
        ),
        SeedKra(
            "kra_2", 2, "KRA 2",
            "Operational Readiness & Force Employment",
            "Operational deployment, force employment, readiness, operational exercises and specialist operational capabilities."
        ),
        SeedKra(
            "kra_3", 3, "KRA 3",
            "Defence, Security & Force Protection",
            "Establishment security, defence arrangements, security audits, internal security and legal coverage."
        ),
        SeedKra(
            "kra_4", 4, "KRA 4",
            "Training, Professional Development & Doctrine",
            "Training standards, course development, professional competence, instructor development and research."
        ),
        SeedKra(
            "kra_5", 5, "KRA 5",
            "Equipment, Infrastructure & Resource Management",
            "Defence equipment, facilities, equipment standardization, procurement and resource requirements."
        ),
        SeedKra(
            "kra_6", 6, "KRA 6",
            "Policies, SOPs, Governance & Institutional Development",
            "Orders, procedures, governance, standardization, inspections and institutional administration."
        ),
        SeedKra(
            "kra_7", 7, "KRA 7",
            "Innovation, Digitalization & Performance Monitoring",
            "Digital systems, performance dashboards, automated reporting and management information."
        ),
        SeedKra(
            "kra_8", 8, "KRA 8",
            "Special Projects, Institutional Coordination & Command Directives",
            "Special assignments, investigations, exceptional coordination requirements and specific DGGO directives."
        )
    )

    // Verbatim official tasks extracted from KRA_91ef98a0.pdf (S/No 1–107, mapped to TSK-1..TSK-107)
    val tasks: List<SeedTask> = listOf(
        // KRA 1 (1–27)
        SeedTask(1, "kra_1", "Structure evaluation and classification of Regiment Wings (SLAF/C.110/4/DGO d/d 31 Aug 26)", listOf("DGO_PP", "SOGO_4"), "Presented CBM, approved to use internally. To be informed during DG's Conf"),
        SeedTask(2, "kra_1", "Career path of Regiment Officers and individual records of command, training and staff appointments", listOf("DGO_PP", "SOGO_1")),
        SeedTask(3, "kra_1", "Career path proposal for Other Ranks", listOf("DGO_PP", "SOGO_4")),
        SeedTask(4, "kra_1", "Employment strategy and common duty policy for Operations Ground Airwomen", listOf("DGO_PP", "SOGO_1")),
        SeedTask(5, "kra_1", "Master Plan for force employment, including specialized and force-protection duties", listOf("DFP", "DSO", "SOGO_3")),
        SeedTask(6, "kra_1", "Review availability of troops at special units and prevent stagnation", listOf("DGO_PP", "DSO", "SOGO_1", "SOGO_3")),
        SeedTask(7, "kra_1", "Multitasking of Officers and Gunners, identifying strength reduction in 2031", listOf("SOGO_1", "SOGO_4")),
        SeedTask(8, "kra_1", "Policy for specialized elements, including Standing Advisory Boards and future manpower plans", listOf("DSO") + allStaffOfficers, "Source sheet lists: DSO / Staff Officers"),
        SeedTask(9, "kra_1", "Promotion proposal for 700 Airmen – remustering programme", listOf("DGO_PP", "SOGO_1")),
        SeedTask(10, "kra_1", "Reserve Squadron and two-flight rotation for ABD training", listOf("DGO_PP", "SOGO_1", "SOGO_4"), "Completed 688, Rest to be followed up (Not Awarded and Surf Tech)"),
        SeedTask(11, "kra_1", "New rotation plan for Officers and review of specializations from Plt Off to Sqn Ldr (Make it in attendance of DAI and DAD)", listOf("DGO_PP", "DSO", "SOGO_1", "SOGO_3")),
        SeedTask(12, "kra_1", "New promotion plan under revised rank structure and employment of medically categorized Gunners on non operational Duties", listOf("DGO_PP", "SOGO_1")),
        SeedTask(13, "kra_1", "AF driving licences for Regiment COs", listOf("DFP", "SOGO_5")),
        SeedTask(14, "kra_1", "Career progression policy for G-OMTs", listOf("DFP", "SOGO_5")),
        SeedTask(15, "kra_1", "Premature sitting of Promotion Exam II and substantive rank for delayed acting Cpls", listOf("DGO_PP", "SOGO_1", "SOGO_4"), "Discussed the matter at CBM on 16 Sep 26"),
        SeedTask(16, "kra_1", "Re-enlistment policy for discharged Operations Ground Trade personnel", listOf("DGO_PP", "SOGO_1", "REC_CO_DOFGO")),
        SeedTask(17, "kra_1", "Recruitment campaign for 800 Operations Ground Airmen and Airwomen in 2027", listOf("REC_CO_DOFGO")),
        SeedTask(18, "kra_1", "Strength review of Operations Ground personnel in AWO, BWO and SWO", listOf("DGO_PP", "SOGO_1"), "Proposal Sent with Annual Posting"),
        SeedTask(19, "kra_1", "Strength review of GDCs, CCs, DART, administrative elements and combat elements", listOf("DFP", "DSO", "SOGO_2", "SOGO_5"), "Proposal Sent with Annual Posting"),
        SeedTask(20, "kra_1", "Employment of Airwomen for golf course maintenance and caddy duties", listOf("DGO_PP", "SOGO_1", "SOGO_8"), "To be presented to CBM on sports pool grounded players only"),
        SeedTask(21, "kra_1", "Review of personnel recruited to Sports Pools and their future employment", listOf("DGO_PP", "SOGO_1")),
        SeedTask(22, "kra_1", "JC&SC DS qualification for Regiment Officers qualified in PSC", listOf("DGO_PP", "SOGO_1")),
        SeedTask(23, "kra_1", "Progress of removal of CSD troops", listOf("DGO_PP", "SOGO_1")),
        SeedTask(24, "kra_1", "Junior Officer employment and posting policy for Directorate of Ground Operations", listOf("DGO_PP", "SOGO_1")),
        SeedTask(25, "kra_1", "Troop-to-task, parade state and strength review of all Regiment Wings", listOf("DGO_PP", "DFP", "SOGO_1", "SOGO_2")),
        SeedTask(26, "kra_1", "Duty monitoring and supervision of Operations Ground personnel deployed outside duties", emptyList(), "Assignment blank in official source document; requires admin assignment."),
        SeedTask(27, "kra_1", "Review of leave/pass/off system adopted by Operations Ground personnel at the Directorate", emptyList(), "Assignment blank in official source document; requires admin assignment."),

        // KRA 2 (28–36)
        SeedTask(28, "kra_2", "EOD/Air Dog deployment strategy", listOf("DSO", "SOGO_5", "SOGO_6")),
        SeedTask(29, "kra_2", "Airwomen deployment for Air Dog duties", listOf("DSO", "SOGO_6", "SOGO_8")),
        SeedTask(30, "kra_2", "Preparation of operational orders for internal security situations, similar to Operation Heart Beat", listOf("SOGO_5")),
        SeedTask(31, "kra_2", "Common Level 1, 2 and 3 operational readiness system to muster reserves for each camp", listOf("DFP", "SOGO_2")),
        SeedTask(32, "kra_2", "Conduct test firing of tear gas guns", listOf("DFP", "SOGO_2"), "Cmdr has approved on 03 Sep 26"),
        SeedTask(33, "kra_2", "Exercise Order for Exercise Iron Wing across six air bases", listOf("DFP", "DSO", "SOGO_3", "SOGO_4")),
        SeedTask(34, "kra_2", "Discussion with CFO on the role of RSF and SERT during disasters", listOf("DSO", "SOGO_3")),
        SeedTask(35, "kra_2", "Streamline the role of Snipers in Regiment Wings and crew-served weapon policy", listOf("DSO", "SOGO_3")),
        SeedTask(36, "kra_2", "Employment of new Air Dogs through AASL", listOf("DSO", "SOGO_6")),

        // KRA 3 (37–49)
        SeedTask(37, "kra_3", "Progress of Boards of Officers on defence matters: common V-area entry SOP, Regiment Instructors for defence duties, BIA security, Regiment Wing HQ/GDC/CC establishments and integrated AFHQ security", listOf("DFP", "SOGO_2")),
        SeedTask(38, "kra_3", "CCTV/drone installation and integration plan for selected defences", listOf("DFP", "SOGO_2")),
        SeedTask(39, "kra_3", "Defence and operational necessity of SLAF Detachment Kappalthurei", listOf("DFP", "SOGO_2")),
        SeedTask(40, "kra_3", "AFHQ ground-floor door locking system", listOf("DFP", "SOGO_2")),
        SeedTask(41, "kra_3", "Improvements to GDC/CC monitoring, supervision and routine checks of defence, IS, DART equipment and operational measures", listOf("DFP", "SOGO_2", "SOGO_3", "SOGO_5")),
        SeedTask(42, "kra_3", "CCTV monitoring system for selected camps (Kat, Anu, Hin, Rma... security aspect)", listOf("DFP", "SOGO_2")),
        SeedTask(43, "kra_3", "Security defence plan and audit of SLAF Station Mattala", listOf("DFP", "SOGO_2")),
        SeedTask(44, "kra_3", "Legal advice for internal security duties", listOf("SOGO_5")),
        SeedTask(45, "kra_3", "Iranamadu incident case study and lessons learned from the security/defence perspective", listOf("DFP", "SOGO_2", "PSO")),
        SeedTask(46, "kra_3", "Automatic gates for V-area establishments", listOf("DFP", "SOGO_2"), "To be presented with CofS remarks"),
        SeedTask(47, "kra_3", "Legal coverage and MOD sanction for Rohingya detention centre at Mullaitivu", listOf("DFP", "SOGO_2")),
        SeedTask(48, "kra_3", "Monthly security review meeting at BIA by a Directorate representative", listOf("DFP", "SOGO_2")),
        SeedTask(49, "kra_3", "SLAF Base Hin International runway security board report", listOf("DFP", "SOGO_2")),

        // KRA 4 (50–65)
        SeedTask(50, "kra_4", "GCT syllabus review", listOf("SOGO_4")),
        SeedTask(51, "kra_4", "Road map for Junior Officers' operational performance development", listOf("SOGO_4")),
        SeedTask(52, "kra_4", "Junior Officers' Instructor Development Programme at CTS DLA", listOf("SOGO_4")),
        SeedTask(53, "kra_4", "Aviation Security training for Airmen", listOf("SOGO_4")),
        SeedTask(54, "kra_4", "Refresher Training Workshops for DIs/GIs at regional levels", listOf("SOGO_4", "SOGO_6")),
        SeedTask(55, "kra_4", "Training syllabus review of specialized training courses", listOf("DSO", "SOGO_3", "SOGO_4", "SOGO_5")),
        SeedTask(56, "kra_4", "Public Order Management training for Airmen", listOf("SOGO_4", "SOGO_5")),
        SeedTask(57, "kra_4", "Aviation Security Awareness Programme for Officers on a payment basis", listOf("SOGO_4")),
        SeedTask(58, "kra_4", "Narcotic detection training for sniffer dog deployment", listOf("SOGO_6")),
        SeedTask(59, "kra_4", "Young Officer Training for Junior Officers, including PFT, firing, swimming, unarmed combat, social dancing, golf and basic management knowledge", listOf("SOGO_4")),
        SeedTask(60, "kra_4", "Air Symposium research paper submissions by Regiment Officers", listOf("SOGO_4")),
        SeedTask(61, "kra_4", "Annual training forecast for Officers and Airmen, identifying maximum releasable personnel", listOf("SOGO_4")),
        SeedTask(62, "kra_4", "Review RSF/SABF basic courses and TE-I syllabuses to determine duration", listOf("DSO", "SOGO_3", "SOGO_4")),
        SeedTask(63, "kra_4", "GI selection test separate from Special Forces, with a separate quota", listOf("SOGO_4")),
        SeedTask(64, "kra_4", "Selection and grooming of potential GI candidates by COs", listOf("SOGO_4")),
        SeedTask(65, "kra_4", "Special training for volunteer Operations Ground personnel on ABD and other specializations", listOf("SOGO_4")),

        // KRA 5 (66–76)
        SeedTask(66, "kra_5", "Standardization of defence equipment at Regiment Wings and new demand plan", listOf("SOGO_7")),
        SeedTask(67, "kra_5", "Serial number system for commonly used defence items and unserviceability reporting", listOf("SOGO_7")),
        SeedTask(68, "kra_5", "SLAF Detachment Kalpitiya Sector HQ and defence improvements", listOf("SOGO_2", "SOGO_5", "SOGO_7"), "On progress"),
        SeedTask(69, "kra_5", "Additional camouflage kits for BIA troops", listOf("SOGO_7")),
        SeedTask(70, "kra_5", "Enclosure to store EOD Emergency Toolbox", listOf("DSO", "SOGO_5")),
        SeedTask(71, "kra_5", "Fund for Directorate of Ground Operations", listOf("SOGO_7")),
        SeedTask(72, "kra_5", "Purchasing of new IS kits", listOf("DSO", "SOGO_5", "SOGO_7")),
        SeedTask(73, "kra_5", "White belts requirement for QDIs", listOf("SOGO_6", "SOGO_7")),
        SeedTask(74, "kra_5", "Solar panel system for Mannar Detachment", listOf("SOGO_7")),
        SeedTask(75, "kra_5", "Purchase of solar lights for security fences", listOf("SOGO_7")),
        SeedTask(76, "kra_5", "RSF/SABF individual combat gear requirement", listOf("DSO", "SOGO_3", "SOGO_7")),

        // KRA 6 (77–94)
        SeedTask(77, "kra_6", "Pre-Commander's inspection system review", allDirectorsAndSOs, "Source sheet lists: All Directors and SOs"),
        SeedTask(78, "kra_6", "Review PTS and other specialized Formation Orders according to training and operational requirements", listOf("DSO", "SOGO_3")),
        SeedTask(79, "kra_6", "Publish complete drill and ceremonial order", listOf("DSO", "SOGO_6")),
        SeedTask(80, "kra_6", "Ceremonial wedding SOP", listOf("DSO", "SOGO_6")),
        SeedTask(81, "kra_6", "Policy for composition, operational and administrative elements, induction, training, posting and roles of Officers and Airwomen in Colour Wing", emptyList(), "Assignment blank in official source document; requires admin assignment."),
        SeedTask(82, "kra_6", "Commissioning Parade procedure", listOf("DSO", "SOGO_6")),
        SeedTask(83, "kra_6", "Review observation reports of DGGO visits to Air Force establishments", allDirectorsAndSOs, "Source sheet lists: All Directors and SOs"),
        SeedTask(84, "kra_6", "Funeral Parade SOP", listOf("SOGO_6")),
        SeedTask(85, "kra_6", "Common PowerPoint presentation format for Regiment Wings", listOf("SOGO_2", "SOGO_4")),
        SeedTask(86, "kra_6", "Operational and administrative considerations when requesting convoys/escorts", listOf("DFP", "SOGO_2"), "Completed and Sent (awaiting official DGGO/PSO verification to mark COMPLETED)"),
        SeedTask(87, "kra_6", "Beret cap badge proposal for Air Ranks", listOf("SOGO_6")),
        SeedTask(88, "kra_6", "Review existing SOPs of Regiment Wings", listOf("SOGO_1"), "Original Ref: SOGO - 1 / CO Mtl"),
        SeedTask(89, "kra_6", "Proposal to design and regularize Colour Wing drill display team uniform", listOf("SOGO_6")),
        SeedTask(90, "kra_6", "Nomination of Chief Guest for Regiment Courses Awarding Ceremony", listOf("SOGO_4"), "Prepare an annual list of nominees from Air Cdre Rank"),
        SeedTask(91, "kra_6", "Standardization of saluting dais at all establishments", listOf("DSO", "SOGO_6")),
        SeedTask(92, "kra_6", "Standardization of words of command by Officers, DIs and GIs", listOf("DSO", "SOGO_6")),
        SeedTask(93, "kra_6", "New drill procedure for Inter-Unit Drill Competition", listOf("DSO", "SOGO_6")),
        SeedTask(94, "kra_6", "Conduct Alpha Day and Bravo Day workshops", listOf("DGO_PP", "SOGO_4")),

        // KRA 7 (95–98)
        SeedTask(95, "kra_7", "New system for DGGO conference and follow-up of RAG areas", listOf("SOGO_7")),
        SeedTask(96, "kra_7", "Dashboard system for Regiment Wing operational and administrative functions", listOf("SOGO_1", "PSO")),
        SeedTask(97, "kra_7", "Functioning of SENTRA application", listOf("PSO")),
        SeedTask(98, "kra_7", "Automated security check-run system", listOf("DFP", "SOGO_2")),

        // KRA 8 (99–107)
        SeedTask(99, "kra_8", "Comprehensive report on functioning of Siththaru sand mining project", listOf("DFP", "SOGO_2")),
        SeedTask(100, "kra_8", "Report on Ampara cattle issue and death of the duty SNCO", listOf("DFP", "SOGO_2")),
        SeedTask(101, "kra_8", "Report on Vavuniya VP DPs vacate", listOf("DFP", "SOGO_2")),
        SeedTask(102, "kra_8", "CTS DLA incidents of trainees breaking out of camp", listOf("DFP", "SOGO_2")),
        SeedTask(103, "kra_8", "Annual get-together of Directorate of Ground Operations", listOf("DGO_PP")),
        SeedTask(104, "kra_8", "Directorate of Ground Operations operational journal and e-album", listOf("SOGO_8")),
        SeedTask(105, "kra_8", "Proposal to replace Operations Ground troops at Siththaru project and release them for Regiment duties", listOf("DFP", "SOGO_2")),
        SeedTask(106, "kra_8", "Flt Lt Sampath conduct issue – reports of CO RMA and CO SABF", listOf("DGO_PP", "SOGO_1")),
        SeedTask(107, "kra_8", "TTS Eka, misuse and issues faced by Operations Ground Instructors", listOf("DGO_PP", "SOGO_1"))
    )
}
